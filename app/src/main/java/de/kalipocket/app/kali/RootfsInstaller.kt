package de.kalipocket.app.kali

import android.system.Os
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

/** Fortschritt der Installation für die Oberfläche. */
sealed interface InstallState {
    data object Idle : InstallState
    data class Downloading(val bytes: Long, val total: Long) : InstallState
    data class Extracting(val files: Int, val current: String) : InstallState
    data object Configuring : InstallState
    data object Done : InstallState
    data class Failed(val message: String) : InstallState
}

/**
 * Lädt das schlanke Kali-NetHunter-Rootfs (minimal, arm64) und entpackt es.
 * Tools werden danach per apt nachinstalliert.
 */
class RootfsInstaller(private val env: KaliEnvironment) {

    companion object {
        private const val ROOTFS_BASE =
            "https://kali.download/nethunter-images/current/rootfs/kali-nethunter-rootfs-minimal-"
    }

    suspend fun install(onState: (InstallState) -> Unit) = withContext(Dispatchers.IO) {
        try {
            if (!env.hasProot) {
                onState(InstallState.Failed("proot fehlt in der App. Bitte das Projekt neu bauen (siehe README)."))
                return@withContext
            }
            download(onState)
            env.deleteRootfs()
            env.rootfs.mkdirs()
            extract(onState)
            onState(InstallState.Configuring)
            configure()
            env.downloadFile.delete()
            env.markInstalled()
            onState(InstallState.Done)
        } catch (e: CancellationException) {
            throw e // Abbruch durch den Nutzer ist kein Fehler
        } catch (e: CancellationException) {
            throw e // Abbruch durch den Nutzer ist kein Fehler
        } catch (e: Exception) {
            onState(InstallState.Failed(e.message ?: e.javaClass.simpleName))
        }
    }

    /** Download mit Fortsetzen, falls er unterbrochen wurde. */
    private suspend fun download(onState: (InstallState) -> Unit) {
        val file = env.downloadFile
        val already = if (file.exists()) file.length() else 0L
        val conn = (URL("$ROOTFS_BASE${env.kaliArch}.tar.xz").openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            if (already > 0) setRequestProperty("Range", "bytes=$already-")
        }
        val code = conn.responseCode
        if (code == 416) { conn.disconnect(); return } // schon vollständig
        if (code !in 200..299) throw IllegalStateException("Download fehlgeschlagen (HTTP $code)")
        val resume = code == 206
        val total = (if (resume) already else 0L) + conn.contentLengthLong
        var done = if (resume) already else 0L

        conn.inputStream.use { input ->
            FileOutputStream(file, resume).use { out ->
                val buf = ByteArray(256 * 1024)
                var lastReport = 0L
                while (true) {
                    coroutineContext.ensureActive()
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    done += n
                    if (done - lastReport > 1_000_000) {
                        lastReport = done
                        onState(InstallState.Downloading(done, total))
                    }
                }
            }
        }
        onState(InstallState.Downloading(done, total))
    }

    private suspend fun extract(onState: (InstallState) -> Unit) {
        val root = env.rootfs.canonicalFile
        val hardLinks = mutableListOf<Pair<File, String>>()
        var count = 0
        TarArchiveInputStream(
            XZCompressorInputStream(BufferedInputStream(env.downloadFile.inputStream(), 1 shl 20))
        ).use { tar ->
            while (true) {
                coroutineContext.ensureActive()
                val entry: TarArchiveEntry = tar.nextEntry ?: break
                val rel = stripTopDir(entry.name) ?: continue
                val target = File(root, rel)
                // Schutz vor Pfaden, die aus dem Rootfs herauszeigen
                if (!target.canonicalPath.startsWith(root.path) && !entry.isSymbolicLink) continue

                when {
                    entry.isDirectory -> target.mkdirs()
                    entry.isSymbolicLink -> {
                        target.parentFile?.mkdirs()
                        target.delete()
                        runCatching { Os.symlink(entry.linkName, target.path) }
                    }
                    entry.isLink -> hardLinks += target to (stripTopDir(entry.linkName) ?: entry.linkName)
                    entry.isFile -> {
                        target.parentFile?.mkdirs()
                        target.delete()
                        FileOutputStream(target).use { tar.copyTo(it, 64 * 1024) }
                    }
                    else -> continue // Gerätedateien usw. werden übersprungen
                }
                if (!entry.isSymbolicLink) runCatching { Os.chmod(target.path, entry.mode and 0x1FF or 0x80) }
                count++
                if (count % 250 == 0) onState(InstallState.Extracting(count, rel))
            }
        }
        // Android erlaubt keine Hardlinks -> Datei kopieren
        hardLinks.forEach { (target, linkRel) ->
            val src = File(root, linkRel)
            if (src.isFile) {
                target.parentFile?.mkdirs()
                src.copyTo(target, overwrite = true)
                runCatching { Os.chmod(target.path, Os.stat(src.path).st_mode and 0x1FF) }
            }
        }
        onState(InstallState.Extracting(count, "fertig"))
    }

    /** Das NetHunter-Archiv steckt in einem Ordner wie "kali-arm64/". */
    private fun stripTopDir(name: String): String? {
        val clean = name.removePrefix("./")
        val first = clean.substringBefore('/')
        val rest = if (first.startsWith("kali-")) clean.substringAfter('/', "") else clean
        return rest.trimEnd('/').ifEmpty { null }
    }

    /** Netz, Hostname und Hinweise einrichten. */
    private fun configure() {
        val r = env.rootfs
        File(r, "etc").mkdirs()
        File(r, "etc/resolv.conf").apply { delete(); writeText("nameserver 1.1.1.1\nnameserver 8.8.8.8\n") }
        File(r, "etc/hosts").writeText("127.0.0.1 localhost\n::1 localhost\n127.0.1.1 kalipocket\n")
        File(r, "etc/hostname").writeText("kalipocket\n")
        listOf("tmp", "root", "dev/shm").forEach { File(r, it).mkdirs() }
        File(r, "tmp").setWritable(true, false)
        File(r, "etc/motd").writeText(
            "\nWillkommen in KaliPocket.\n" +
                "Tools nachinstallieren: apt update && apt install <tool>\n" +
                "Nur in eigenen oder freigegebenen Umgebungen testen.\n\n"
        )
        env.prepare()
    }
}
