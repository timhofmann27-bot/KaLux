package de.kalipocket.app.terminal

import android.content.Context
import android.util.Log
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.terminal.TerminalSession
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient

/**
 * Eingabe für das Terminal: Tastatur, Zusatztasten und Gesten.
 *
 * Strg und Alt aus der Zusatzleiste gelten jeweils für die nächste Taste und
 * springen danach von selbst zurück.
 */
class TerminalInput(
    private val context: Context,
    private val onCloseFinished: (TerminalSession) -> Unit,
) : TerminalViewClient {

    var ctrl by mutableStateOf(false)
    var alt by mutableStateOf(false)

    private val prefs = context.getSharedPreferences("terminal", Context.MODE_PRIVATE)
    var fontSizeSp by mutableFloatStateOf(prefs.getFloat("fontSize", 12f))
        private set

    var view: TerminalView? = null

    fun fontSizePx(): Int = (fontSizeSp * context.resources.displayMetrics.density).toInt()

    /** Taste ohne Zeichen, z. B. Pfeile, Tab oder Esc. */
    fun sendKey(keyCode: Int) {
        val v = view ?: return
        var meta = 0
        if (readControlKey()) meta = meta or KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
        if (readAltKey()) meta = meta or KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON
        v.onKeyDown(
            keyCode,
            KeyEvent(0, 0, KeyEvent.ACTION_DOWN, keyCode, 0, meta, KeyCharacterMap.VIRTUAL_KEYBOARD, 0),
        )
    }

    fun sendText(text: String) {
        val v = view ?: return
        text.codePoints().forEach { v.inputCodePoint(it, false, false) }
    }

    fun showKeyboard() {
        val v = view ?: return
        v.requestFocus()
        context.getSystemService(InputMethodManager::class.java).showSoftInput(v, 0)
    }

    fun hideKeyboard() {
        val v = view ?: return
        context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(v.windowToken, 0)
    }

    /** Zwei-Finger-Zoom ändert die Schriftgröße in ganzen Schritten. */
    override fun onScale(scale: Float): Float {
        if (scale in 0.9f..1.1f) return scale
        fontSizeSp = (fontSizeSp + if (scale > 1f) 1f else -1f).coerceIn(6f, 32f)
        prefs.edit().putFloat("fontSize", fontSizeSp).apply()
        view?.setTextSize(fontSizePx())
        return 1f
    }

    override fun onSingleTapUp(e: MotionEvent?) = showKeyboard()
    override fun onLongPress(event: MotionEvent?) = false // Standard: Text markieren
    override fun copyModeChanged(copyMode: Boolean) = Unit

    override fun onKeyDown(keyCode: Int, e: KeyEvent?, session: TerminalSession?): Boolean {
        if (session != null && keyCode == KeyEvent.KEYCODE_ENTER && session.emulator != null && !session.isRunning) {
            onCloseFinished(session)
            return true
        }
        return false
    }

    override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession?): Boolean {
        // Manche Tastaturen schicken Enter als Zeichen statt als Taste.
        if (session != null && (codePoint == 13 || codePoint == 10) && !session.isRunning) {
            onCloseFinished(session)
            return true
        }
        return false
    }

    override fun onKeyUp(keyCode: Int, e: KeyEvent?) = false
    override fun readControlKey(): Boolean = ctrl.also { ctrl = false }
    override fun readAltKey(): Boolean = alt.also { alt = false }
    override fun readShiftKey() = false
    override fun readFnKey() = false

    override fun shouldBackButtonBeMappedToEscape() = false
    // Ohne das sammeln viele Tastaturen ganze Wörter, bevor sie etwas schicken.
    override fun shouldEnforceCharBasedInput() = true
    override fun shouldUseCtrlSpaceWorkaround() = false
    override fun isTerminalViewSelected() = true
    override fun onEmulatorSet() = Unit

    override fun logError(tag: String?, message: String?) { Log.e(tag, message.orEmpty()) }
    override fun logWarn(tag: String?, message: String?) { Log.w(tag, message.orEmpty()) }
    override fun logInfo(tag: String?, message: String?) = Unit
    override fun logDebug(tag: String?, message: String?) = Unit
    override fun logVerbose(tag: String?, message: String?) = Unit
    override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) { Log.e(tag, message, e) }
    override fun logStackTrace(tag: String?, e: Exception?) { Log.e(tag, "Terminal-Fehler", e) }
}
