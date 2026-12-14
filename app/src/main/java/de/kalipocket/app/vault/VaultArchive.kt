package de.kalipocket.app.vault

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes

/**
 * Packt den Tresor-Ordner als tar. Es zählen nur normale Dateien und Ordner:
 * Symlinks und Gerätedateien bleiben draußen, damit beim Entpacken nichts
 * außerhalb des Tresors landet.
 */
object VaultArchive {

    /** Gibt die Zahl der gepackten Dateien zurück. */
    fun pack(dir: File, out: OutputStream): Int {
        var count = 0
        val tar = TarArchiveOutputStream(out).apply {
            setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
            setBigNumberMode(TarArchiveOutputStream.BIGNUMBER_POSIX)
        }
        val root = dir.toPath()
        Files.walkFileTree(root, object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(path: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (path != root) {
                    tar.putArchiveEntry(TarArchiveEntry(root.relativize(path).toString() + "/"))
                    tar.closeArchiveEntry()
                }
                return FileVisitResult.CONTINUE
            }

            override fun visitFile(path: Path, attrs: BasicFileAttributes): FileVisitResult {
                if (!attrs.isRegularFile) return FileVisitResult.CONTINUE
                val entry = TarArchiveEntry(root.relativize(path).toString())
                entry.size = attrs.size()
                entry.mode = if (Files.isExecutable(path)) "100700".toInt(8) else "100600".toInt(8)
                tar.putArchiveEntry(entry)
                Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS).use { it.copyTo(tar) }
                tar.closeArchiveEntry()
                count++
                return FileVisitResult.CONTINUE
            }
        })
        tar.finish()
        return count
    }

    /** Entpackt in [dir], das leer sein oder fehlen muss. */
    fun unpack(input: InputStream, dir: File) {
        dir.mkdirs()
        if (dir.list()?.isNotEmpty() == true) throw IOException("Zielordner ist nicht leer")
        val root = dir.canonicalFile
        val tar = TarArchiveInputStream(input)
        while (true) {
            val entry = tar.nextEntry ?: break
            val target = File(root, entry.name).canonicalFile
            if (!target.path.startsWith(root.path + File.separator)) throw IOException("Ungültiger Pfad im Tresor: ${entry.name}")
            when {
                entry.isDirectory -> target.mkdirs()
                entry.isFile -> {
                    target.parentFile?.mkdirs()
                    target.outputStream().use { tar.copyTo(it) }
                    target.setReadable(true, true)
                    target.setWritable(true, true)
                    if (entry.mode and "100".toInt(8) != 0) target.setExecutable(true, true)
                }
                else -> Unit // Symlinks und Sonderdateien gibt es im Tresor nicht.
            }
        }
    }

    /** Löscht [dir] samt Inhalt, ohne Symlinks nach draußen zu folgen. */
    fun deleteTree(dir: File) {
        val root = dir.toPath()
        if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS)) return
        if (Files.isSymbolicLink(root)) { Files.delete(root); return }
        Files.walkFileTree(root, object : SimpleFileVisitor<Path>() {
            override fun visitFile(path: Path, attrs: BasicFileAttributes): FileVisitResult {
                Files.delete(path)
                return FileVisitResult.CONTINUE
            }

            override fun postVisitDirectory(path: Path, e: IOException?): FileVisitResult {
                Files.delete(path)
                return FileVisitResult.CONTINUE
            }
        })
    }
}
