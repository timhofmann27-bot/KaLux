package de.kalipocket.app.kali

import java.io.File

/**
 * Android verbietet Apps das Lesen einiger /proc-Dateien. Programme wie
 * top, ps oder apt stolpern sonst darüber. Wir legen harmlose Ersatzdateien
 * an und binden sie per proot ein (wie proot-distro bei Termux).
 */
object FakeProc {
    val FILES = mapOf(
        "loadavg" to "0.12 0.07 0.02 2/165 765\n",
        "stat" to """
            cpu  1957 0 2877 93280 262 342 254 87 0 0
            cpu0 31 0 226 12027 82 10 4 9 0 0
            ctxt 140223
            btime 1680020856
            processes 772
            procs_running 2
            procs_blocked 0
        """.trimIndent() + "\n",
        "uptime" to "124.08 932.80\n",
        "version" to "Linux version 6.1.0-kalipocket (proot) #1 SMP PREEMPT\n",
        "vmstat" to "nr_free_pages 136970\nnr_zone_inactive_anon 1\nnr_zone_active_anon 1\n",
    )

    fun write(dir: File) {
        dir.mkdirs()
        FILES.forEach { (name, content) ->
            val f = File(dir, name)
            if (!f.exists()) f.writeText(content)
        }
    }
}
