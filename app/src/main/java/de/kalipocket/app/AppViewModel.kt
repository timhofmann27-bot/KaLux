package de.kalipocket.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.kalipocket.app.kali.InstallState
import de.kalipocket.app.kali.RootfsInstaller
import de.kalipocket.app.launcher.KaliFunction
import de.kalipocket.app.launcher.LauncherMode
import de.kalipocket.app.launcher.PinStore
import de.kalipocket.app.launcher.SlotStore
import de.kalipocket.app.tasks.TaskManager
import de.kalipocket.app.terminal.TerminalTab
import de.kalipocket.app.tools.ToolCategory
import de.kalipocket.app.tools.installedPackages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { Home, Installer, Terminal, Desktop, Packages, Tools, Settings, Apps, Vault, Onboarding, Servers, Files, Browser, Tasks }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val kali = app as KaliApp
    val env = kali.env
    private val installer = RootfsInstaller(env)
    val terminals = kali.terminals
    val desktop = kali.desktop
    val tasks = kali.tasks

    var screen by mutableStateOf(
        when {
            env.isInstalled -> Screen.Home
            !kali.onboardingDone -> Screen.Onboarding
            else -> Screen.Installer
        }
    )
        private set
    var kaliInstalled by mutableStateOf(env.isInstalled)
        private set
    var installState by mutableStateOf<InstallState>(InstallState.Idle)
        private set

    private var installJob: Job? = null
    private var wipeJob: Job? = null

    /** Filter und Ziel der Tool-Hilfe. Kategorie null = alle. */
    var toolCategory by mutableStateOf<ToolCategory?>(null)
    var toolTarget by mutableStateOf("")
    /** Installierte Kali-Pakete, null solange sie noch nicht gelesen sind. */
    var packages by mutableStateOf<Set<String>?>(null)
        private set

    /** Angeheftete Einträge der Seitenleiste. */
    val pins = PinStore(app)

    /** Sieben feste Schnellstart-Felder der Seitenleiste. */
    val slots = SlotStore(app)

    /** Feld, für das die App-Übersicht gerade eine App auswählen lässt, sonst null. */
    var pickingSlot by mutableStateOf<Int?>(null)
        private set

    /** Öffnet die App-Übersicht zum Belegen oder Austauschen von Feld [index]. */
    fun pickAppForSlot(index: Int) {
        open(Screen.Apps)
        pickingSlot = index
    }

    /** Seitenleiste per Wisch vom linken Rand eingeblendet? */
    var sidebarOpen by mutableStateOf(false)

    /** Öffnet eine angeheftete Kali-Funktion. */
    fun open(function: KaliFunction) {
        sidebarOpen = false
        when (function) {
            KaliFunction.Terminal -> open(Screen.Terminal)
            KaliFunction.Desktop -> open(Screen.Desktop)
            KaliFunction.Tools -> openTools(null)
        }
    }

    /** Ist KaliPocket als Startbildschirm eingeschaltet? */
    var launcherMode by mutableStateOf(LauncherMode.isEnabled(app))
        private set

    fun switchLauncherMode(on: Boolean) {
        val context = getApplication<Application>()
        if (on) LauncherMode.enable(context) else LauncherMode.disable(context)
        launcherMode = on
    }

    /** Home-Taste gedrückt, während KaliPocket Startbildschirm ist. */
    fun goHome() {
        sidebarOpen = false
        if (kaliInstalled) screen = Screen.Home
    }

    /** Wohin "Zurück" aus dem Terminal und aus der Tool-Hilfe führt. */
    private var terminalReturn = Screen.Home
    private var toolsReturn = Screen.Home

    fun open(target: Screen) {
        sidebarOpen = false
        pickingSlot = null
        if (target == Screen.Terminal) terminalReturn = Screen.Home
        screen = target
    }

    fun back() {
        pickingSlot = null
        screen = when (screen) {
            Screen.Terminal -> terminalReturn
            Screen.Tools -> toolsReturn
            else -> Screen.Home
        }
    }

    fun openTools(category: ToolCategory?) {
        toolCategory = category
        toolsReturn = screen.takeIf { it == Screen.Packages } ?: Screen.Home
        screen = Screen.Tools
    }

    /**
     * Schreibt [command] ins Terminal. Nur mit [execute] wird er auch gestartet.
     * [newTab] öffnet dafür immer einen eigenen Tab, z. B. für jede SSH-Verbindung.
     */
    fun runInTerminal(command: String, execute: Boolean, newTab: Boolean = false) {
        terminals.enter(command, execute, newTab)
        terminalReturn = screen
        screen = Screen.Terminal
    }

    /** Öffnet einen Terminal-Tab aus dem Task-Manager. „Zurück“ führt wieder dorthin. */
    fun openTerminalTab(tab: TerminalTab) {
        terminals.select(tab)
        sidebarOpen = false
        terminalReturn = Screen.Tasks
        screen = Screen.Terminal
    }

    /** Beenden-Aktionen laufen weiter, auch wenn der Task-Manager zwischendurch verlassen wird. */
    fun runTask(block: suspend TaskManager.() -> Unit) {
        viewModelScope.launch { tasks.block() }
    }

    suspend fun refreshPackages() {
        packages = withContext(Dispatchers.IO) { runCatching { installedPackages(env.rootfs) }.getOrDefault(emptySet()) }
    }

    /** Ende der Einführung beim ersten Start. */
    fun finishOnboarding() {
        kali.onboardingDone = true
        screen = if (env.isInstalled) Screen.Home else Screen.Installer
    }

    fun startInstall() {
        if (installJob?.isActive == true) return
        installJob = viewModelScope.launch {
            kali.installing = true
            try {
                wipeJob?.join()
                installer.install { installState = it }
            } finally {
                kali.installing = false
            }
            kaliInstalled = env.isInstalled
        }
    }

    fun cancelInstall() {
        installJob?.cancel()
        installState = InstallState.Idle
    }

    fun reinstall() {
        desktop.stop()
        terminals.closeAll()
        kaliInstalled = false
        installState = InstallState.Idle
        screen = Screen.Installer
        // Löschen dauert bei zehntausenden Dateien: nicht im Haupt-Thread.
        // startInstall() wartet, bis dieser Job fertig ist.
        wipeJob = viewModelScope.launch(Dispatchers.IO) {
            // Offenen Tresor vorher verschließen. Er liegt außerhalb von Kali und bleibt erhalten.
            kali.vault.close()
            env.wipe()
        }
    }
}
