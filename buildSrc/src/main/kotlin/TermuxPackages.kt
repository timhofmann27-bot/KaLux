import org.apache.commons.compress.archivers.ar.ArArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.gradle.api.GradleException
import org.gradle.api.logging.Logger
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.net.URI

/**
 * Holt die von Termux für Android gebauten proot-Binaries und legt
 * sie als lib*.so in jniLibs ab. Android packt nur Dateien mit diesem
 * Namensmuster ins nativeLibraryDir, und nur dort sind sie ausführbar.
 *
 *   proot                 -> libproot.so
 *   libexec/proot/loader  -> libproot-loader.so
 *   libexec/proot/loader32-> libproot-loader32.so (falls vorhanden)
 *   lib/libtalloc.so.2    -> libtalloc.so
 *   lib/libandroid-shmem.so -> libandroid-shmem.so (von proot benötigt)
 */
object TermuxPackages {
    private val mirrors = listOf(
        "https://packages-cf.termux.dev/apt/termux-main/",
        "https://packages.termux.dev/apt/termux-main/",
        "https://grimler.se/termux/termux-main/",
    )

    private val required = listOf(
        "libproot.so", "libproot-loader.so", "libtalloc.so", "libandroid-shmem.so",
    )

    fun isComplete(dir: File) = required.all { File(dir, it).length() > 0 }

    fun fetchProot(outDir: File, arch: String, log: Logger) {
        outDir.mkdirs()
        var lastError: Exception? = null
        for (mirror in mirrors) {
            try {
                log.lifecycle("KaliPocket: lade Termux-Paketindex von $mirror")
                val index = download(mirror + "dists/stable/main/binary-$arch/Packages").toString(Charsets.UTF_8)
                val proot = debFiles(download(mirror + filenameOf(index, "proot")))
                val talloc = debFiles(download(mirror + filenameOf(index, "libtalloc")))
                val shmem = debFiles(download(mirror + filenameOf(index, "libandroid-shmem")))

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

    private fun filenameOf(index: String, pkg: String): String =
        index.split("\n\n").firstOrNull { it.lineSequence().any { l -> l == "Package: $pkg" } }
            ?.lineSequence()?.firstOrNull { it.startsWith("Filename: ") }
            ?.removePrefix("Filename: ")?.trim()
            ?: throw GradleException("Paket $pkg nicht im Termux-Index gefunden")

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
