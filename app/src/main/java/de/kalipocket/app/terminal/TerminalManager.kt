package de.kalipocket.app.terminal

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.terminal.TerminalColors
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import de.kalipocket.app.kali.KaliEnvironment
import java.util.Properties

/** Ein Terminal-Tab: eine Kali-Shell mit eigenem Pseudo-Terminal. */
class TerminalTab(val number: Int, val session: TerminalSession) {
    var finished by mutableStateOf(false)
        internal set

    /** Eingabe, die auf den ersten Prompt der Shell wartet. */
    internal var pendingInput: String? = null

    /** Wartet die Shell an einem leeren Prompt? Sonst läuft gerade ein Programm. */
    internal fun atPrompt(): Boolean {
        val emulator = session.emulator ?: return false
        if (finished || emulator.isAlternateBufferActive) return false
        val row = emulator.cursorRow
        val line = emulator.screen.getSelectedText(0, row, emulator.mColumns, row).trimEnd()
        return line.endsWith("#") || line.endsWith("$")
    }
}

/**
 * Hält alle Terminal-Tabs. Lebt in der Application, damit die Shells
 * weiterlaufen, auch wenn Android die Oberfläche schließt.
 */
class TerminalManager(
    private val context: Context,
    private val env: KaliEnvironment,
    private val onRunningChanged: () -> Unit,
) : TerminalSessionClient {

    val tabs = mutableStateListOf<TerminalTab>()
    var current by mutableStateOf<TerminalTab?>(null)
        private set

    val runningCount: Int get() = tabs.count { !it.finished }

    /** Die gerade sichtbare Ansicht. Nur sie muss neu gezeichnet werden. */
    private var view: TerminalView? = null
    private var nextNumber = 1

    init {
        TerminalColors.COLOR_SCHEME.updateWith(Properties().apply {
            put("background", "#0A0A0A")
            put("foreground", "#E6E6E6")
            put("cursor", "#2BD4C4")
            put("color4", "#5FA8FF") // Blau des Kali-Prompts, auf Schwarz besser lesbar
            put("color12", "#7DB9FF")
        })
    }

    fun openTab() {
        env.prepare()
        val command = env.prootCommand()
        val environment = env.prootEnvironment().map { (k, v) -> "$k=$v" }
        // Die Shell startet erst, wenn die Ansicht ihre Größe kennt.
        val session = TerminalSession(
            command.first(), env.rootfs.absolutePath,
            command.toTypedArray(), environment.toTypedArray(),
            SCROLLBACK_ROWS, this,
        )
        val tab = TerminalTab(nextNumber++, session)
        tabs += tab
        current = tab
        onRunningChanged()
    }

    /**
     * Schreibt [command] an den Prompt, mit [execute] inklusive Enter. Läuft im
     * aktuellen Tab schon etwas oder ist [newTab] gesetzt, öffnet sich dafür ein neuer.
     */
    fun enter(command: String, execute: Boolean, newTab: Boolean = false) {
        val text = if (execute) command + "\r" else command
        val tab = current
        if (!newTab && tab != null && tab.pendingInput == null && tab.atPrompt()) {
            tab.session.write(text)
        } else {
            openTab()
            current?.pendingInput = text
        }
    }

    fun select(tab: TerminalTab) { current = tab }

    fun close(tab: TerminalTab) {
        val index = tabs.indexOf(tab)
        if (index < 0) return
        tabs.removeAt(index)
        tab.session.finishIfRunning()
        if (current === tab) current = tabs.getOrNull(index) ?: tabs.lastOrNull()
        if (tabs.isEmpty()) nextNumber = 1
        onRunningChanged()
    }

    fun closeAll() = tabs.toList().forEach(::close)

    fun attach(target: TerminalView) { view = target }
    fun detach(target: TerminalView) { if (view === target) view = null }

    fun paste(session: TerminalSession) {
        val clip = context.getSystemService(ClipboardManager::class.java).primaryClip ?: return
        if (clip.itemCount == 0) return
        val text = clip.getItemAt(0).coerceToText(context)
        if (text.isNotEmpty()) session.emulator?.paste(text.toString())
    }

    private fun viewOf(session: TerminalSession): TerminalView? = view?.takeIf { it.currentSession === session }

    // --- Rückmeldungen der Sitzungen (immer im Haupt-Thread) ---

    override fun onTextChanged(session: TerminalSession) {
        viewOf(session)?.onScreenUpdated()
        val tab = tabs.firstOrNull { it.session === session } ?: return
        val text = tab.pendingInput ?: return
        if (tab.atPrompt()) {
            tab.pendingInput = null
            session.write(text)
        }
    }

    override fun onTitleChanged(session: TerminalSession) = Unit

    override fun onSessionFinished(session: TerminalSession) {
        tabs.firstOrNull { it.session === session }?.finished = true
        onRunningChanged()
    }

    override fun onCopyTextToClipboard(session: TerminalSession, text: String) {
        context.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("KaliPocket", text))
    }

    override fun onPasteTextFromClipboard(session: TerminalSession) = paste(session)

    override fun onBell(session: TerminalSession) {
        viewOf(session)?.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)
    }

    override fun onColorsChanged(session: TerminalSession) { (viewOf(session) as View?)?.invalidate() }
    override fun onTerminalCursorStateChange(state: Boolean) = Unit
    override fun getTerminalCursorStyle(): Int? = null

    override fun logError(tag: String?, message: String?) { Log.e(tag, message.orEmpty()) }
    override fun logWarn(tag: String?, message: String?) { Log.w(tag, message.orEmpty()) }
    // Bewusst stumm: Hier könnten Eingaben oder Ausgaben im Systemprotokoll landen.
    override fun logInfo(tag: String?, message: String?) = Unit
    override fun logDebug(tag: String?, message: String?) = Unit
    override fun logVerbose(tag: String?, message: String?) = Unit
    override fun logStackTraceWithMessage(tag: String?, message: String?, e: Exception?) { Log.e(tag, message, e) }
    override fun logStackTrace(tag: String?, e: Exception?) { Log.e(tag, "Terminal-Fehler", e) }

    private companion object {
        const val SCROLLBACK_ROWS = 5000
    }
}
