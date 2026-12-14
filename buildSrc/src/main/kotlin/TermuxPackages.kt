import org.apache.commons.compress.archivers.ar.ArArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.gradle.api.GradleException
import org.gradle.api.logging.Logger
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.net.URI
import java.security.MessageDigest

/**
 * Schnellweg zum Entwickeln (-PprebuiltProot): Holt die von Termux für Android
 * gebauten proot-Binaries. Standard ist der Bau aus dem Quellcode mit
 * native/build-proot.sh, und nur der ist für F-Droid zulässig.
 *
 * Android packt nur Dateien namens lib*.so ins nativeLibraryDir, und nur dort
 * sind sie ausführbar. Deshalb landen sie unter diesen Namen in jniLibs:
 *
 *   proot                 -> libproot.so
 *   libexec/proot/loader  -> libproot-loader.so
 *   libexec/proot/loader32-> libproot-loader32.so (falls vorhanden)
 *   lib/libtalloc.so.2    -> libtalloc.so
 *   lib/libandroid-shmem.so -> libandroid-shmem.so (von proot benötigt)
 *
 * Version und SHA-256 jedes Pakets stehen fest im Code. So landet in jedem
 * Build dasselbe proot, und ein manipulierter Spiegel fällt sofort auf.
 *
 * Aktualisieren: Filename und SHA256 aus
 * https://packages.termux.dev/apt/termux-main/dists/stable/main/binary-<arch>/Packages
 * übernehmen (aarch64 und x86_64). Termux löscht alte Versionen irgendwann von
 * den Spiegeln; schlägt der Download mit 404 fehl, ist genau das fällig.
 */
object TermuxPackages {
    private val mirrors = listOf(
        "https://packages-cf.termux.dev/apt/termux-main/",
        "https://packages.termux.dev/apt/termux-main/",
        "https://grimler.se/termux/termux-main/",
    )

    /** Ein festgelegtes .deb: Pfad auf dem Spiegel und erwartete SHA-256. */
    private class Pinned(val path: String, val sha256: String)

    private class PinnedSet(val proot: Pinned, val talloc: Pinned, val shmem: Pinned)

    private val pinned = mapOf(
        "aarch64" to PinnedSet(
            proot = Pinned(
                "pool/main/p/proot/proot_5.1.107.105_aarch64.deb",
                "da329490a50b9708d3be17357013cb3cd1c20b84c1849b51d437cb19ea2b1439",
            ),
            talloc = Pinned(
                "pool/main/libt/libtalloc/libtalloc_2.5.0_aarch64.deb",
                "556591f43bb773ad8777e1a29522640866a55f95dab71914418b94a8c58ad5a7",
            ),
            shmem = Pinned(
                "pool/main/liba/libandroid-shmem/libandroid-shmem_0.7_aarch64.deb",
                "0da3a24d558b93c92bcf8d611e0826a99ff96e396b148e6cdf33b47c47c57ff6",
            ),
        ),
        "x86_64" to PinnedSet(
            proot = Pinned(
                "pool/main/p/proot/proot_5.1.107.105_x86_64.deb",
                "34ffe5451db21351365202c4932b0713d668628c34aad4a04046fe2dacc9e388",
            ),
            talloc = Pinned(
                "pool/main/libt/libtalloc/libtalloc_2.5.0_x86_64.deb",
                "b8c6d95f20075dc1f9ec6573575b2444e8d526e48e0d8d6d5cf4e071e6e06530",
            ),
            shmem = Pinned(
                "pool/main/liba/libandroid-shmem/libandroid-shmem_0.7_x86_64.deb",
                "ffa9e4c87467b158b148d0ff92dda796aa038276c2075af3269cdcdb06f25797",
            ),
        ),
    )

    /** Ändert sich, sobald hier ein anderes Paket eingetragen wird. */
    fun version(arch: String): String =
        pinned[arch]?.let { "${it.proot.sha256} ${it.talloc.sha256} ${it.shmem.sha256}" } ?: arch

    fun fetchProot(outDir: File, arch: String, log: Logger) {
        val pins = pinned[arch] ?: throw GradleException("Keine festen proot-Pakete für $arch hinterlegt")
        outDir.mkdirs()
        var lastError: Exception? = null
        for (mirror in mirrors) {
            try {
                log.lifecycle("KaliPocket: lade proot-Pakete ($arch) von $mirror")
                val proot = debFiles(downloadVerified(mirror, pins.proot))
                val talloc = debFiles(downloadVerified(mirror, pins.talloc))
                val shmem = debFiles(downloadVerified(mirror, pins.shmem))

                write(outDir, "libproot.so", proot.pick("bin/proot"))
                write(outDir, "libproot-loader.so", proot.pick("libexec/proot/loader"))
                proot.find("libexec/proot/loader32")?.let { write(outDir, "libproot-loader32.so", it) }
                write(outDir, "libtalloc.so", talloc.pick("lib/libtalloc.so.2"))
                write(outDir, "libandroid-shmem.so", shmem.pick("lib/libandroid-shmem.so"))
                log.lifecycle("KaliPocket: proot-Binaries liegen in $outDir")
                return
            } catch (e: Exception) {
                log.warn("KaliPocket: Spiegel $mirror fehlgeschlagen: ${e.message}")
                lastError = e
            }
        }
        throw GradleException(
            "proot konnte nicht geladen werden. Siehe README, Abschnitt " +
                "'proot manuell einfügen'.", lastError
        )
    }

    /** Lädt ein .deb und gibt es nur zurück, wenn die Prüfsumme stimmt. */
    private fun downloadVerified(mirror: String, pkg: Pinned): ByteArray {
        val bytes = download(mirror + pkg.path)
        val actual = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
        if (actual != pkg.sha256) throw GradleException(
            "Prüfsumme von ${pkg.path} stimmt nicht: erwartet ${pkg.sha256}, erhalten $actual"
        )
        return bytes
    }

    private fun download(url: String): ByteArray =
        URI(url).toURL().openConnection().apply {
            connectTimeout = 20_000; readTimeout = 60_000
        }.getInputStream().use { it.readBytes() }

    /** Pfad (ab .../usr/) -> Inhalt; Symlinks werden aufgelöst. */
    private class DebFiles(val files: Map<String, ByteArray>, val links: Map<String, String>) {
        fun find(path: String): ByteArray? {
            var p = path
            repeat(8) {
                files[p]?.let { return it }
                val target = links[p] ?: return null
                p = if (target.startsWith("/")) target.substringAfter("/usr/")
                else (p.substringBeforeLast('/', "") + "/" + target).trimStart('/')
            }
            return null
        }
        fun pick(path: String) = find(path) ?: throw GradleException("$path fehlt im Paket")
    }

    private fun debFiles(deb: ByteArray): DebFiles {
        ArArchiveInputStream(ByteArrayInputStream(deb)).use { ar ->
            while (true) {
                val entry = ar.nextEntry ?: break
                if (entry.name.startsWith("data.tar")) {
                    val raw = ar.readBytes()
                    val stream: InputStream = if (entry.name.endsWith(".xz"))
                        XZCompressorInputStream(ByteArrayInputStream(raw)) else ByteArrayInputStream(raw)
                    return readTar(stream)
                }
            }
        }
        throw GradleException("data.tar nicht im .deb gefunden")
    }

    private fun readTar(input: InputStream): DebFiles {
        val files = mutableMapOf<String, ByteArray>()
        val links = mutableMapOf<String, String>()
        TarArchiveInputStream(input).use { tar ->
            while (true) {
                val e = tar.nextEntry ?: break
                val key = e.name.substringAfter("/usr/", "")
                if (key.isEmpty()) continue
                when {
                    e.isSymbolicLink -> links[key] = e.linkName
                    e.isFile -> files[key] = tar.readBytes()
                }
            }
        }
        return DebFiles(files, links)
    }

    private fun write(dir: File, name: String, bytes: ByteArray) {
        File(dir, name).apply { writeBytes(bytes); setExecutable(true, false) }
    }
}
