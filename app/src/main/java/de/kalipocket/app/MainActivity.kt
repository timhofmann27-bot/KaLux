package de.kalipocket.app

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
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import de.kalipocket.app.kali.InstallState
import de.kalipocket.app.ui.HomeScreen
import de.kalipocket.app.ui.InstallerScreen
import de.kalipocket.app.ui.PlaceholderScreen
import de.kalipocket.app.ui.TerminalScreen
import de.kalipocket.app.ui.theme.KaliPocketTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enterImmersiveMode()
        setContent {
            KaliPocketTheme {
                KeepScreenOnWhileInstalling()
                BackHandler(enabled = vm.screen != Screen.Home && vm.kaliInstalled) { vm.back() }
                AnimatedContent(
                    targetState = vm.screen,
                    transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.96f)) togetherWith fadeOut() },
                    label = "screen",
                ) { screen ->
                    when (screen) {
                        Screen.Home -> HomeScreen(vm)
                        Screen.Installer -> InstallerScreen(vm)
                        Screen.Terminal -> TerminalScreen(vm)
                        Screen.Tools -> PlaceholderScreen(
                            "Tool-Hilfe",
                            "Kommt in Meilenstein 4: Karten für nmap, Hydra, sqlmap, Metasploit und mehr. " +
                                "Mit Erklärung, Beispielen und einem Knopf, der den Befehl ins Terminal schickt.",
                            onBack = vm::back,
                        )
                        Screen.Settings -> PlaceholderScreen(
                            "Einstellungen",
                            "Kommt in Meilenstein 5: Assistent für die HyperOS-Akku-Einstellungen, " +
                                "Speicherzugriff und Neuinstallation.",
                            onBack = vm::back,
                            actionLabel = "Kali neu installieren",
                            onAction = vm::reinstall,
                        )
                    }
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enterImmersiveMode()
    }

    /** Android-Leisten ausblenden, damit sich die App wie ein eigenes Handy anfühlt. */
    private fun enterImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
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
