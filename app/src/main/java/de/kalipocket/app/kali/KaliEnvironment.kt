package de.kalipocket.app.kali

import android.content.Context
import android.system.Os
import java.io.File

/**
 * Alle Pfade der Kali-Umgebung und der Aufbau des proot-Befehls.
 *
 * Aufbau im App-Speicher (/data/data/de.kalipocket.app/files):
 *   kali/       Kali-Rootfs
 *   tmp/        Temp-Ordner für proot
 *   lib/        libtalloc.so.2 -> Symlink ins nativeLibraryDir
 *   fakeproc/   Ersatz für /proc-Dateien, die Android sperrt
 */
class KaliEnvironment(context: Context) {
    private val files: File = context.filesDir
    private val nativeDir = File(context.applicationInfo.nativeLibraryDir)

    val rootfs = File(files, "kali")
    val tmpDir = File(files, "tmp")
    val libDir = File(files, "lib")
    val fakeProc = File(files, "fakeproc")
    val downloadFile = File(context.cacheDir, "kali-rootfs.tar.xz")
    private val installedMarker = File(files, ".kali-installed")

    val prootBinary = File(nativeDir, "libproot.so")
    private val loader = File(nativeDir, "libproot-loader.so")
    private val loader32 = File(nativeDir, "libproot-loader32.so")

    val isInstalled: Boolean get() = installedMarker.exists() && File(rootfs, "bin").exists()
    /** x86_64 gibt es nur in Emulator-Builds (siehe README), sonst immer arm64. */
    val kaliArch: String = if (nativeDir.name == "x86_64") "amd64" else "arm64"
    val hasProot: Boolean get() = prootBinary.exists()

    fun markInstalled() = installedMarker.writeText(System.currentTimeMillis().toString())

    fun wipe() {
        installedMarker.delete()
        deleteRootfs()
        downloadFile.delete()
    }

    /** rm folgt anders als File.deleteRecursively() keinen Symlinks aus dem Rootfs hinaus. */
    fun deleteRootfs() {
        ProcessBuilder("/system/bin/rm", "-rf", rootfs.absolutePath).start().waitFor()
    }

    /** Vorbereitung vor jedem Start: Temp-Ordner, Bibliotheks-Link, /proc-Ersatz. */
    fun prepare() {
        tmpDir.mkdirs()
        libDir.mkdirs()
        val talloc = File(libDir, "libtalloc.so.2")
        val tallocTarget = File(nativeDir, "libtalloc.so").absolutePath
        // nativeLibraryDir ändert sich bei jedem App-Update, der alte Link zeigt dann ins Leere.
        if (runCatching { Os.readlink(talloc.path) }.getOrNull() != tallocTarget) {
            talloc.delete()
            Os.symlink(tallocTarget, talloc.path)
        }
        FakeProc.write(fakeProc)
    }

    fun prootEnvironment(): Map<String, String> = buildMap {
        put("PROOT_TMP_DIR", tmpDir.absolutePath)
        put("PROOT_LOADER", loader.absolutePath)
        if (loader32.exists()) put("PROOT_LOADER_32", loader32.absolutePath)
        // libDir: libtalloc.so.2, nativeDir: libandroid-shmem.so
        put("LD_LIBRARY_PATH", "${libDir.absolutePath}:${nativeDir.absolutePath}")
    }

    /**
     * Befehl, der [command] als root in Kali ausführt.
     * Ohne [command] startet eine Login-Shell.
     */
    fun prootCommand(command: String? = null): List<String> {
        val r = rootfs.absolutePath
        val args = mutableListOf(
            prootBinary.absolutePath,
            "--kill-on-exit",
            "--link2symlink",
            "--sysvipc",
            "-0",
            "-r", r,
            "-b", "/dev",
            "-b", "/proc",
            "-b", "/sys",
            "-b", "/dev/urandom:/dev/random",
            "-b", "$r/tmp:/dev/shm",
            "-w", "/root",
        )
        // Handy-Speicher unter /sdcard, wie bei Termux. Nur mit Speicher-Erlaubnis, sonst warnt proot.
        if (File(PHONE_STORAGE).canRead()) args += listOf("-b", "$PHONE_STORAGE:/sdcard")
        FakeProc.FILES.keys.forEach { name ->
            args += listOf("-b", "${File(fakeProc, name).absolutePath}:/proc/$name")
        }
        args += listOf(
            "/usr/bin/env", "-i",
            "HOME=/root",
            "USER=root",
            "TERM=xterm-256color",
            "LANG=C.UTF-8",
            "DISPLAY=$DISPLAY",
            "LIBGL_ALWAYS_SOFTWARE=1",
            "NO_AT_BRIDGE=1",
            // Die Sandbox von Firefox verträgt sich nicht mit proot, sonst stürzt jeder Tab ab.
            "MOZ_DISABLE_CONTENT_SANDBOX=1",
            "TMPDIR=/tmp",
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
        )
        args += if (command == null) listOf("/bin/bash", "--login")
        else listOf("/bin/bash", "-lc", command)
        return args
    }

    companion object {
        /** Der Desktop der App. Grafische Programme aus dem Terminal erscheinen auch dort. */
        const val DISPLAY = ":0"
        /** Interner Speicher des Handys, für Kali unter /sdcard. */
        const val PHONE_STORAGE = "/storage/emulated/0"
    }
}
