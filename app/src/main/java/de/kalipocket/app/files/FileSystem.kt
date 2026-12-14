package de.kalipocket.app.files

import java.io.File
import java.io.IOException
import java.nio.file.Files

/** Die beiden Speicherorte, die der Dateimanager kennt. */
enum class Volume(val label: String) {
    /** Das Kali-Dateisystem im App-Speicher. Pfade wie in Kali, z. B. /root. */
    Kali("Kali"),
    /** Der interne Speicher des Handys. In Kali unter /sdcard sichtbar. */
    Phone("Handy"),
}

/** Ein Ort in einem [Volume]. [path] ist immer absolut und normalisiert, "/" ist die Wurzel. */
data class Place(val volume: Volume, val path: String) {
    val name: String get() = path.substringAfterLast('/').ifEmpty { volume.label }
    val isRoot: Boolean get() = path == "/"
    val parent: Place? get() = if (isRoot) null else copy(path = path.substringBeforeLast('/').ifEmpty { "/" })
    fun child(name: String) = copy(path = if (isRoot) "/$name" else "$path/$name")

    /** Liegt dieser Ort in [other] oder ist er [other] selbst? */
    fun isInside(other: Place) =
        volume == other.volume && (path == other.path || other.isRoot || path.startsWith(other.path + "/"))

    /** Pfad, unter dem Kali diesen Ort sieht. */
    val kaliPath: String get() = when (volume) {
        Volume.Kali -> path
        Volume.Phone -> if (isRoot) FileSystem.PHONE_IN_KALI else FileSystem.PHONE_IN_KALI + path
    }
}

/** Ein Eintrag in einem Ordner. [isDir] gilt auch für Verknüpfungen auf Ordner. */
data class Entry(
    val place: Place,
    val isDir: Boolean,
    val isLink: Boolean,
    /** Ziel einer Verknüpfung, wie es in der Verknüpfung steht. */
    val linkTarget: String?,
    val size: Long,
    val modified: Long,
    /** Verknüpfung, deren Ziel fehlt. */
    val broken: Boolean = false,
) {
    val name: String get() = place.name
}

/** Ergebnis einer Sammel-Aktion. */
data class OpResult(val done: Int, val failed: Int, val skipped: Int = 0)

/**
 * Dateizugriff für Kali und Handy-Speicher.
 *
 * Im Kali-Dateisystem zeigen absolute Verknüpfungen (z. B. /etc/alternatives/…)
 * auf Kali-Pfade, nicht auf Pfade des Handys. Darum löst [resolve] sie selbst
 * innerhalb der Wurzel auf, statt sie dem Betriebssystem zu überlassen.
 */
class FileSystem(private val kaliRoot: File, private val phoneRoot: File) {

    fun root(volume: Volume): File = when (volume) {
        Volume.Kali -> kaliRoot
        Volume.Phone -> phoneRoot
    }

    /** Echte Datei hinter [place], alle Verknüpfungen aufgelöst. */
    fun hostOf(place: Place): File = resolve(root(place.volume), place.path, followLast = true)

    /** Datei hinter [place], die letzte Verknüpfung selbst bleibt stehen (für Umbenennen, Löschen). */
    fun linkOf(place: Place): File = resolve(root(place.volume), place.path, followLast = false)

    fun exists(place: Place): Boolean = isLink(linkOf(place)) || linkOf(place).exists()

    fun isDirectory(place: Place): Boolean = hostOf(place).isDirectory

    /** Inhalt eines Ordners: Ordner zuerst, dann nach Name. */
    fun list(dir: Place, showHidden: Boolean): List<Entry> {
        val host = hostOf(dir)
        val names = host.list() ?: throw IOException("Ordner lässt sich nicht lesen")
        return names
            .filter { !it.startsWith(L2S_PREFIX) && (showHidden || !it.startsWith(".")) }
            .map { entry(dir.child(it), File(host, it)) }
            .sortedWith(compareBy<Entry>({ !it.isDir }, { it.name.lowercase() }, { it.name }))
    }

    private fun entry(place: Place, file: File): Entry {
        val link = isLink(file)
        if (!link) {
            val dir = file.isDirectory
            return Entry(place, dir, false, null, if (dir) 0 else file.length(), file.lastModified())
        }
        val target = runCatching { Files.readSymbolicLink(file.toPath()).toString() }.getOrNull()
        val real = hostOf(place)
        return Entry(
            place, real.isDirectory, true, target,
            if (real.isFile) real.length() else 0, file.lastModified(),
            broken = !real.exists(),
        )
    }

    fun mkdir(dir: Place, name: String): Place {
        checkName(name)
        val target = File(hostOf(dir), name)
        if (exists(target)) throw IOException("„$name“ gibt es hier schon")
        if (!target.mkdir()) throw IOException("Ordner ließ sich nicht anlegen")
        return dir.child(name)
    }

    fun createFile(dir: Place, name: String): Place {
        checkName(name)
        val target = File(hostOf(dir), name)
        if (exists(target)) throw IOException("„$name“ gibt es hier schon")
        if (!target.createNewFile()) throw IOException("Datei ließ sich nicht anlegen")
        return dir.child(name)
    }

    fun rename(place: Place, newName: String): Place {
        checkName(newName)
        if (newName == place.name) return place
        val from = linkOf(place)
        val to = File(from.parentFile, newName)
        if (exists(to)) throw IOException("„$newName“ gibt es hier schon")
        if (!from.renameTo(to)) throw IOException("Umbenennen ging nicht")
        return place.parent!!.child(newName)
    }

    /** Kopiert [items] nach [destDir]. Gleiche Namen bekommen „(2)“, „(3)“ … angehängt. */
    fun copy(items: List<Place>, destDir: Place, progress: (String) -> Unit = {}): OpResult =
        transfer(items, destDir, move = false, progress)

    /** Verschiebt [items] nach [destDir]. Innerhalb eines Speicherorts ohne Kopieren. */
    fun move(items: List<Place>, destDir: Place, progress: (String) -> Unit = {}): OpResult =
        transfer(items, destDir, move = true, progress)

    private fun transfer(items: List<Place>, destDir: Place, move: Boolean, progress: (String) -> Unit): OpResult {
        val dest = hostOf(destDir)
        if (!dest.isDirectory) throw IOException("Ziel ist kein Ordner")
        var done = 0
        var failed = 0
        val counter = Counter(progress)
        for (item in items) {
            if (destDir.isInside(item)) throw IOException("„${item.name}“ kann nicht in sich selbst landen")
            // Verschieben in denselben Ordner ändert nichts.
            if (move && item.parent == destDir) { done++; continue }
            val target = uniqueTarget(dest, item.name)
            val ok = if (move && item.volume == destDir.volume && linkOf(item).renameTo(target)) {
                true
            } else {
                val copied = copyNode(item, target, destDir.volume, counter)
                copied && (!move || deleteNode(linkOf(item)))
            }
            if (ok) done++ else failed++
        }
        return OpResult(done, failed, counter.skipped)
    }

    private class Counter(val progress: (String) -> Unit) {
        var files = 0
        var skipped = 0
        fun tick(name: String) { files++; progress("$files: $name") }
    }

    private fun copyNode(src: Place, target: File, targetVolume: Volume, counter: Counter): Boolean {
        val file = linkOf(src)
        counter.tick(src.name)
        if (isLink(file)) {
            // Kali → Kali: Verknüpfung als Verknüpfung behalten.
            if (src.volume == Volume.Kali && targetVolume == Volume.Kali) {
                return runCatching { Files.createSymbolicLink(target.toPath(), Files.readSymbolicLink(file.toPath())) }.isSuccess
            }
            // Der Handy-Speicher kennt keine Verknüpfungen: Dateien kopieren, Ordner-Verknüpfungen auslassen.
            val real = hostOf(src)
            if (!real.isFile) { counter.skipped++; return true }
            return copyFile(real, target)
        }
        if (file.isDirectory) {
            if (!target.mkdir()) return false
            var ok = true
            file.list()?.forEach { name ->
                if (!name.startsWith(L2S_PREFIX)) ok = copyNode(src.child(name), File(target, name), targetVolume, counter) && ok
            }
            target.setLastModified(file.lastModified())
            return ok
        }
        if (file.isFile) return copyFile(file, target)
        // Gerätedateien, Pipes, Sockets: nicht kopierbar.
        counter.skipped++
        return true
    }

    private fun copyFile(from: File, to: File): Boolean = runCatching {
        from.inputStream().use { input -> to.outputStream().use { input.copyTo(it, 64 * 1024) } }
        to.setLastModified(from.lastModified())
        if (from.canExecute()) to.setExecutable(true, false)
    }.isSuccess

    /** Löscht [items] samt Inhalt. Verknüpfungen werden gelöscht, nie ihr Ziel. */
    fun delete(items: List<Place>): OpResult {
        var done = 0
        var failed = 0
        items.forEach { if (deleteNode(linkOf(it))) done++ else failed++ }
        return OpResult(done, failed)
    }

    private fun deleteNode(file: File): Boolean {
        if (!isLink(file) && file.isDirectory) {
            // In Kali gibt es Ordner ohne Schreibrecht (z. B. 555), die Android sonst nicht leeren kann.
            file.setWritable(true, true)
            file.list()?.forEach { deleteNode(File(file, it)) }
        }
        return file.delete() || !exists(file)
    }

    fun readText(place: Place, maxBytes: Int): String? {
        val file = hostOf(place)
        if (file.length() > maxBytes) return null
        return file.readText()
    }

    fun writeText(place: Place, text: String) = hostOf(place).writeText(text)

    /** Sieht der Anfang der Datei wie Text aus (keine Null-Bytes, gültiges UTF-8)? */
    fun looksLikeText(place: Place): Boolean = runCatching {
        val bytes = hostOf(place).inputStream().use { input ->
            val buf = ByteArray(8192)
            val n = input.read(buf)
            if (n <= 0) return true
            buf.copyOf(n)
        }
        if (bytes.any { it == 0.toByte() }) return false
        // endOfInput = false: ein am Puffer-Ende abgeschnittenes Zeichen ist kein Fehler.
        val out = java.nio.CharBuffer.allocate(bytes.size)
        !Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes), out, false).isError
    }.getOrDefault(false)

    private fun uniqueTarget(dir: File, name: String): File {
        var target = File(dir, name)
        if (!exists(target)) return target
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        val base = name.substring(0, dot)
        val ext = name.substring(dot)
        var i = 2
        while (exists(target)) target = File(dir, "$base ($i)$ext").also { i++ }
        return target
    }

    private fun exists(file: File) = isLink(file) || file.exists()

    companion object {
        /** Wo Kali den Handy-Speicher einhängt (siehe KaliEnvironment). */
        const val PHONE_IN_KALI = "/sdcard"
        /** Hilfsdateien von proot --link2symlink, nie anzeigen. */
        const val L2S_PREFIX = ".l2s."
        private const val MAX_LINKS = 40

        private fun isLink(file: File) = Files.isSymbolicLink(file.toPath())

        fun checkName(name: String) {
            if (name.isBlank() || name == "." || name == ".." || '/' in name || '\u0000' in name) {
                throw IOException("Ungültiger Name")
            }
        }

        /**
         * Löst [path] innerhalb von [root] auf. Absolute Verknüpfungsziele gelten als
         * Pfade unter [root]; „..“ führt nie über [root] hinaus.
         */
        fun resolve(root: File, path: String, followLast: Boolean): File {
            val rootPath = root.absolutePath
            val pending = ArrayDeque(path.split('/'))
            val current = ArrayList<String>()
            var hops = 0
            while (pending.isNotEmpty()) {
                val part = pending.removeFirst()
                when (part) {
                    "", "." -> continue
                    ".." -> { current.removeLastOrNull(); continue }
                }
                val candidate = File(root, (current + part).joinToString("/"))
                val last = pending.none { it.isNotEmpty() && it != "." }
                val link = (followLast || !last) && Files.isSymbolicLink(candidate.toPath())
                if (!link || ++hops > MAX_LINKS) { current += part; continue }
                var target = Files.readSymbolicLink(candidate.toPath()).toString()
                if (target.startsWith("/")) {
                    // Manche Verknüpfungen (proot --link2symlink) zeigen auf den echten Pfad im App-Speicher.
                    if (target == rootPath || target.startsWith("$rootPath/")) target = target.removePrefix(rootPath)
                    current.clear()
                }
                target.split('/').asReversed().forEach { pending.addFirst(it) }
            }
            return File(root, current.joinToString("/"))
        }

        /** Für die Shell sicher in einfache Anführungszeichen gesetzt. */
        fun shellQuote(s: String) = "'" + s.replace("'", "'\\''") + "'"
    }
}
