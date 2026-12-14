package de.kalipocket.app.status

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.kalipocket.app.KaliApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class StatusViewModel(app: Application) : AndroidViewModel(app) {
    private val kali = app as KaliApp
    private val monitor = kali.status

    val vpn: VpnStatus get() = monitor.vpn
    val ports: PortStatus? get() = monitor.ports
    val scanning: Boolean get() = monitor.scanning

    val autoScanSeconds: Int get() = monitor.autoScanSeconds
    fun setAutoScan(seconds: Int) = monitor.setAutoScan(seconds)

    /** true, solange die Automatik wegen eines laufenden Terminal-Programms wartet. */
    var autoPaused by mutableStateOf(false)
        private set

    /**
     * Prüft regelmäßig, solange die Statusleiste sichtbar ist. Aus einem
     * LaunchedEffect aufrufen, dann endet die Schleife mit der Anzeige.
     */
    suspend fun autoScanLoop() {
        while (true) {
            val seconds = monitor.autoScanSeconds
            if (seconds <= 0) { autoPaused = false; delay(2_000); continue }
            val busy = kali.terminals.tabs.any { !it.finished && !it.atPrompt() }
            autoPaused = busy
            if (ScanSchedule.mayAutoScan(seconds, busy)) monitor.scanPorts()
            delay(seconds * 1_000L)
        }
    }

    /** [thorough]: alle 65535 Ports statt der häufigen. Dauert einige Sekunden. */
    fun scan(thorough: Boolean = false) {
        viewModelScope.launch { monitor.scanPorts(thorough) }
    }
}
