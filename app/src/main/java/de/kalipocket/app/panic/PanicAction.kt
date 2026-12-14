package de.kalipocket.app.panic

import android.content.ClipboardManager
import android.os.Build
import android.os.Process
import de.kalipocket.app.KaliApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Der Sicherheitsknopf: beendet alles in Kali, verschließt den Tresor und
 * löscht den Verlauf. Reihenfolge ist wichtig: Erst müssen die Shells tot sein,
 * sonst schreibt bash beim Beenden ihren Verlauf gleich wieder auf die Platte.
 */
class PanicAction(private val app: KaliApp) {

    suspend fun run(): PanicReport {
        // 1. Terminals und Desktop der App schließen (Haupt-Thread).
        withContext(Dispatchers.Main) {
            app.desktop.stop()
            app.terminals.closeAll()
        }
        // 2. Was übrig ist (Dienste, Hintergrundprozesse), hart beenden.
        val killed = withContext(Dispatchers.IO) { killAll() }
        // Höchstens 2 Sekunden warten, bis alle weg sind (Kinder können kurz nachrücken).
        for (attempt in 1..20) {
            val remaining = withContext(Dispatchers.IO) { scan() }
            if (remaining.isEmpty()) break
            remaining.forEach { Process.sendSignal(it, Process.SIGNAL_KILL) }
            delay(100)
        }
        // 3. Tresor verschließen, 4. Verlauf löschen.
        val vault = app.vault.close()
        val deleted = withContext(Dispatchers.IO) { HistoryWiper.wipe(app.env.rootfs) }
        // 5. Zwischenablage leeren, falls dort ein Befehl oder Passwort aus dem Terminal liegt.
        withContext(Dispatchers.Main) { clearClipboard() }
        return PanicReport(
            killedProcesses = killed,
            stillRunning = withContext(Dispatchers.IO) { scan() }.size,
            vaultClosed = vault.isSuccess,
            vaultError = vault.exceptionOrNull()?.message,
            deletedHistory = deleted,
        )
    }

    private fun scan() = ProcessScanner.kaliPids(File("/proc"), Process.myUid(), Process.myPid())

    private fun killAll(): Int {
        val pids = scan()
        pids.forEach { Process.sendSignal(it, Process.SIGNAL_KILL) }
        return pids.size
    }

    private fun clearClipboard() {
        val clipboard = app.getSystemService(ClipboardManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) runCatching { clipboard.clearPrimaryClip() }
    }
}
