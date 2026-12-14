package de.kalipocket.app

import android.app.Application
import de.kalipocket.app.desktop.DesktopManager
import de.kalipocket.app.kali.KaliEnvironment
import de.kalipocket.app.panic.PanicAction
import de.kalipocket.app.service.KaliService
import de.kalipocket.app.status.StatusMonitor
import de.kalipocket.app.tasks.TaskManager
import de.kalipocket.app.terminal.TerminalManager
import de.kalipocket.app.vault.VaultManager

/** Alles, was länger leben muss als die Oberfläche. Nur im Haupt-Thread benutzen. */
class KaliApp : Application() {
    val env by lazy { KaliEnvironment(this) }
    val terminals by lazy { TerminalManager(this, env) { KaliService.update(this) } }
    val desktop by lazy { DesktopManager(this, env) { KaliService.update(this) } }
    val tasks by lazy { TaskManager(terminals, desktop) }
    val vault by lazy { VaultManager(this, env) }
    val status by lazy { StatusMonitor(this) }
    val panic by lazy { PanicAction(this) }

    override fun onCreate() {
        super.onCreate()
        // Schließt einen Tresor, der beim letzten Beenden der App offen geblieben ist.
        vault
    }

    /** Wurde die Einführung beim ersten Start schon gezeigt? */
    var onboardingDone: Boolean
        get() = prefs.getBoolean("onboardingDone", false)
        set(value) = prefs.edit().putBoolean("onboardingDone", value).apply()

    /** Läuft gerade die Kali-Installation? */
    var installing = false
        set(value) {
            field = value
            KaliService.update(this)
        }

    /** Bei ausgeschaltetem Bildschirm weiterrechnen. Kostet Akku, daher aus. */
    var keepCpuAwake: Boolean
        get() = prefs.getBoolean("keepCpuAwake", false)
        set(value) {
            prefs.edit().putBoolean("keepCpuAwake", value).apply()
            KaliService.update(this)
        }

    val hasWork: Boolean get() = installing || desktop.isActive || terminals.runningCount > 0

    private val prefs by lazy { getSharedPreferences("app", MODE_PRIVATE) }
}
