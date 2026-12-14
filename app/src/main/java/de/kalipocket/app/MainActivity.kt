package de.kalipocket.app

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import de.kalipocket.app.kali.InstallState
import de.kalipocket.app.ui.AppDrawerScreen
import de.kalipocket.app.ui.BrowserScreen
import de.kalipocket.app.ui.DesktopScreen
import de.kalipocket.app.ui.EdgeSidebarHost
import de.kalipocket.app.ui.FilesScreen
import de.kalipocket.app.ui.HomeScreen
import de.kalipocket.app.ui.InstallerScreen
import de.kalipocket.app.ui.OnboardingScreen
import de.kalipocket.app.ui.PackagesScreen
import de.kalipocket.app.ui.SettingsScreen
import de.kalipocket.app.ui.LauncherSidebar
import de.kalipocket.app.ui.PanicButton
import de.kalipocket.app.ui.SecurityStatusBar
import de.kalipocket.app.ui.ServersScreen
import de.kalipocket.app.ui.TasksScreen
import de.kalipocket.app.ui.TerminalScreen
import de.kalipocket.app.ui.ToolsScreen
import de.kalipocket.app.ui.VaultScreen
import de.kalipocket.app.ui.theme.KaliPocketTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applySystemBars()
        setContent {
            KaliPocketTheme {
                KeepScreenOnWhileInstalling()
                BackHandler(enabled = vm.screen != Screen.Home && vm.kaliInstalled) { vm.back() }
                // Als Startbildschirm darf "Zurück" die App nicht schließen.
                BackHandler(enabled = vm.launcherMode && (vm.screen == Screen.Home || !vm.kaliInstalled)) {}
                LaunchedEffect(vm.launcherMode) { applySystemBars() }
                BackHandler(enabled = vm.sidebarOpen) { vm.sidebarOpen = false }
                // Seitenleiste per Wisch vom linken Rand. Nicht auf dem Desktop (Trackpad)
                // und nicht auf Home, dort ist sie fest sichtbar.
                val edgeSwipe = vm.kaliInstalled && vm.screen != Screen.Desktop && vm.screen != Screen.Home
                EdgeSidebarHost(vm, enabled = edgeSwipe) {
                    AnimatedContent(
                        targetState = vm.screen,
                        transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.96f)) togetherWith fadeOut() },
                        label = "screen",
                    ) { screen ->
                        when (screen) {
                            Screen.Home -> HomeScreen(
                                vm,
                                onOpenApps = { vm.open(Screen.Apps) },
                                onOpenVault = { vm.open(Screen.Vault) },
                                statusBar = { SecurityStatusBar() },
                                safetyButton = { PanicButton() },
                                sidebar = { LauncherSidebar(vm) },
                            )
                            Screen.Installer -> InstallerScreen(vm)
                            Screen.Terminal -> TerminalScreen(vm)
                            Screen.Desktop -> DesktopScreen(vm)
                            Screen.Packages -> PackagesScreen(vm)
                            Screen.Tools -> ToolsScreen(vm)
                            Screen.Settings -> SettingsScreen(vm)
                            Screen.Apps -> AppDrawerScreen(vm)
                            Screen.Vault -> VaultScreen(vm)
                            Screen.Onboarding -> OnboardingScreen(vm)
                            Screen.Servers -> ServersScreen(vm)
                            Screen.Files -> FilesScreen(vm)
                            Screen.Browser -> BrowserScreen(vm)
                            Screen.Tasks -> TasksScreen(vm)
                        }
                    }
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applySystemBars()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Home-Taste, während KaliPocket Startbildschirm ist: zurück zu den Kacheln.
        if (intent.hasCategory(Intent.CATEGORY_HOME)) vm.goHome()
    }

    /**
     * Android-Leisten ausblenden, damit sich die App wie ein eigenes Handy anfühlt.
     * Als Startbildschirm bleiben sie sichtbar, damit Zurück, Home und die
     * App-Übersicht immer erreichbar sind.
     */
    private fun applySystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            if (vm.launcherMode) {
                show(WindowInsetsCompat.Type.systemBars())
            } else {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }

    @Composable
    private fun KeepScreenOnWhileInstalling() {
        val busy = vm.installState.let {
            it is InstallState.Downloading || it is InstallState.Extracting || it is InstallState.Configuring
        }
        SideEffect {
            if (busy) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}
