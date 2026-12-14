package de.kalipocket.app.vault

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.kalipocket.app.KaliApp
import kotlinx.coroutines.launch

class VaultViewModel(app: Application) : AndroidViewModel(app) {
    private val vault = (app as KaliApp).vault

    val state: VaultState get() = vault.state
    val busy: Boolean get() = vault.busy
    val path: String get() = vault.kaliPath

    /** Hinweis oder Fehler unter den Eingabefeldern. */
    var message by mutableStateOf<String?>(null)
        private set

    fun clearMessage() { message = null }

    fun setUp(pin: String, repeat: String) {
        message = when {
            !PinRules.isValid(pin) -> "Die PIN braucht ${PinRules.MIN_LENGTH} bis ${PinRules.MAX_LENGTH} Ziffern."
            pin != repeat -> "Die beiden PINs stimmen nicht überein."
            else -> null
        }
        if (message != null) return
        viewModelScope.launch {
            vault.setUp(pin.toCharArray()).onFailure { message = "Tresor ließ sich nicht anlegen: ${it.message}" }
        }
    }

    fun open(pin: String) {
        viewModelScope.launch {
            message = when (val result = vault.open(pin.toCharArray())) {
                OpenResult.Opened -> null
                is OpenResult.WrongPin ->
                    if (result.waitMillis > 0) "Falsche PIN. Nächster Versuch in ${duration(result.waitMillis)}."
                    else "Falsche PIN."
                is OpenResult.MustWait -> "Zu viele Fehlversuche. Nächster Versuch in ${duration(result.waitMillis)}."
                is OpenResult.Failed -> "Tresor ließ sich nicht öffnen: ${result.message}"
            }
        }
    }

    fun close() {
        viewModelScope.launch {
            vault.close()
                .onSuccess { message = if (it == 1) "1 Datei sicher verschlossen." else "$it Dateien sicher verschlossen." }
                .onFailure { message = "Verschließen fehlgeschlagen: ${it.message}" }
        }
    }

    fun changePin(old: String, new: String, repeat: String) {
        message = when {
            !PinRules.isValid(new) -> "Die neue PIN braucht ${PinRules.MIN_LENGTH} bis ${PinRules.MAX_LENGTH} Ziffern."
            new != repeat -> "Die beiden neuen PINs stimmen nicht überein."
            else -> null
        }
        if (message != null) return
        viewModelScope.launch {
            vault.changePin(old.toCharArray(), new.toCharArray())
                .onSuccess { message = "PIN geändert." }
                .onFailure { message = if (it is WrongPinException) "Die alte PIN stimmt nicht." else "Fehler: ${it.message}" }
        }
    }

    fun reset() {
        viewModelScope.launch {
            vault.reset()
                .onSuccess { message = "Tresor gelöscht." }
                .onFailure { message = "Löschen fehlgeschlagen: ${it.message}" }
        }
    }

    private fun duration(ms: Long): String {
        val seconds = (ms + 999) / 1000
        return if (seconds < 120) "$seconds Sekunden" else "${(seconds + 59) / 60} Minuten"
    }
}
