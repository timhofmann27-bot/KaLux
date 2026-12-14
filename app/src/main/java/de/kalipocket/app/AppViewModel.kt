package de.kalipocket.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.kalipocket.app.kali.InstallState
import de.kalipocket.app.kali.RootfsInstaller
import de.kalipocket.app.tools.ToolCategory
import de.kalipocket.app.tools.installedPackages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { Home, Installer, Terminal, Desktop, Tools, Settings, Vault, Onboarding }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val kali = app as KaliApp
    val env = kali.env
    private val installer = RootfsInstaller(env)
    val terminals = kali.terminals
    val desktop = kali.desktop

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

    /** Wohin "Zurück" aus dem Terminal führt. */
    private var terminalReturn = Screen.Home

    fun open(target: Screen) {
        if (target == Screen.Terminal) terminalReturn = Screen.Home
        screen = target
    }

    fun back() {
        screen = if (screen == Screen.Terminal) terminalReturn else Screen.Home
    }

    fun openTools(category: ToolCategory?) {
        toolCategory = category
        screen = Screen.Tools
    }

    /** Schreibt [command] ins Terminal. Nur mit [execute] wird er auch gestartet. */
    fun runInTerminal(command: String, execute: Boolean) {
        terminals.enter(command, execute)
        terminalReturn = screen.takeIf { it == Screen.Desktop } ?: Screen.Tools
        screen = Screen.Terminal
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
