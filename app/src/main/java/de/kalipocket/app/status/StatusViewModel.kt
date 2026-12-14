package de.kalipocket.app.status

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.kalipocket.app.KaliApp
import kotlinx.coroutines.launch

class StatusViewModel(app: Application) : AndroidViewModel(app) {
    private val monitor = (app as KaliApp).status

    val vpn: VpnStatus get() = monitor.vpn
    val ports: PortStatus? get() = monitor.ports
    val scanning: Boolean get() = monitor.scanning

    /** [thorough]: alle 65535 Ports statt der häufigen. Dauert einige Sekunden. */
    fun scan(thorough: Boolean = false) {
        viewModelScope.launch { monitor.scanPorts(thorough) }
    }
}
