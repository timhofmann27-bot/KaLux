package de.kalipocket.app.panic

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.kalipocket.app.KaliApp
import kotlinx.coroutines.launch

class PanicViewModel(app: Application) : AndroidViewModel(app) {
    private val panic = (app as KaliApp).panic

    var running by mutableStateOf(false)
        private set
    /** Ergebnis des letzten Durchlaufs, bis es weggetippt wird. */
    var report by mutableStateOf<PanicReport?>(null)
        private set

    fun run() {
        if (running) return
        running = true
        viewModelScope.launch {
            try {
                report = panic.run()
            } finally {
                running = false
            }
        }
    }

    fun dismissReport() { report = null }
}
