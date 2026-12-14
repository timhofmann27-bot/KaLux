package de.kalipocket.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.kalipocket.app.kali.InstallState
import de.kalipocket.app.kali.KaliEnvironment
import de.kalipocket.app.kali.RootfsInstaller
import de.kalipocket.app.terminal.TerminalManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

enum class Screen { Home, Installer, Terminal, Tools, Settings }

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val env = KaliEnvironment(app)
    private val installer = RootfsInstaller(env)
    val terminals = TerminalManager(app, env)

    var screen by mutableStateOf(if (env.isInstalled) Screen.Home else Screen.Installer)
        private set
    var kaliInstalled by mutableStateOf(env.isInstalled)
        private set
    var installState by mutableStateOf<InstallState>(InstallState.Idle)
        private set

    private var installJob: Job? = null
    private var wipeJob: Job? = null

    fun open(target: Screen) { screen = target }
    fun back() { if (screen != Screen.Home) screen = Screen.Home }

    fun startInstall() {
        if (installJob?.isActive == true) return
        installJob = viewModelScope.launch {
            wipeJob?.join()
            installer.install { installState = it }
            kaliInstalled = env.isInstalled
        }
    }

    fun cancelInstall() {
        installJob?.cancel()
        installState = InstallState.Idle
    }

    fun reinstall() {
        terminals.closeAll()
        kaliInstalled = false
        installState = InstallState.Idle
        screen = Screen.Installer
        // Löschen dauert bei zehntausenden Dateien: nicht im Haupt-Thread.
        // startInstall() wartet, bis dieser Job fertig ist.
        wipeJob = viewModelScope.launch(Dispatchers.IO) { env.wipe() }
    }

    override fun onCleared() = terminals.closeAll()
}
