package de.kalipocket.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.kalipocket.app.AppViewModel
import de.kalipocket.app.Screen
import de.kalipocket.app.kali.InstallState
import de.kalipocket.app.ui.icons.KpIcons
import de.kalipocket.app.ui.theme.Accent

/** Erster Start: Kali herunterladen, entpacken, einrichten. */
@Composable
fun InstallerScreen(vm: AppViewModel) {
    val state = vm.installState
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(40.dp))
        Icon(KpIcons.Mark, null, tint = Accent, modifier = Modifier.size(72.dp))
        Text("Hexdeck einrichten", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Beim ersten Start wird ein schlankes Kali Linux (ca. 150 MB Download, " +
                "ca. 700 MB entpackt) in die App geladen. Root ist nicht nötig. " +
                "Tools installierst du später per Knopf nach.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Kali kommt direkt vom Kali-Server (kali.download), nicht aus dem App-Store. " +
                "Die Programme darin und alles, was du später nachinstallierst, hat der Store " +
                "nicht geprüft. Der Download startet erst, wenn du auf „Kali installieren“ tippst.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Step("1. Herunterladen", state is InstallState.Downloading, state.isAfter(1))
                Step("2. Entpacken", state is InstallState.Extracting, state.isAfter(2))
                Step("3. Einrichten", state is InstallState.Configuring, state is InstallState.Done)

                when (state) {
                    is InstallState.Downloading -> {
                        val progress = if (state.total > 0) state.bytes.toFloat() / state.total else 0f
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        Text("${mb(state.bytes)} / ${mb(state.total)} MB", fontSize = 13.sp)
                    }
                    is InstallState.Extracting -> {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text("${state.files} Dateien · ${state.current.takeLast(40)}", fontSize = 13.sp, maxLines = 1)
                    }
                    is InstallState.Configuring -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    is InstallState.Failed -> Text("Fehler: ${state.message}", color = MaterialTheme.colorScheme.error)
                    else -> {}
                }
            }
        }

        when (state) {
            InstallState.Idle, is InstallState.Failed -> {
                Button(onClick = vm::startInstall, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text(if (state is InstallState.Failed) "Erneut versuchen" else "Kali installieren")
                }
                Text(
                    "Tipp: WLAN nutzen und die App während der Installation geöffnet lassen. " +
                        "Ein abgebrochener Download wird fortgesetzt.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            InstallState.Done -> Button(
                onClick = { vm.open(Screen.Home) },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("Los geht's") }
            else -> OutlinedButton(onClick = vm::cancelInstall, modifier = Modifier.fillMaxWidth()) {
                Text("Abbrechen")
            }
        }

        Text(
            "Nur in eigenen oder ausdrücklich freigegebenen Umgebungen testen.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Step(label: String, active: Boolean, done: Boolean) {
    val prefix = when { done -> "✓ "; active -> "▶ "; else -> "○ " }
    Text(
        prefix + label,
        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
        color = when {
            done -> MaterialTheme.colorScheme.secondary
            active -> MaterialTheme.colorScheme.onSurface
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
    )
}

private fun InstallState.isAfter(step: Int): Boolean = when (this) {
    is InstallState.Extracting -> step < 2
    InstallState.Configuring -> step < 3
    InstallState.Done -> true
    else -> false
}

private fun mb(bytes: Long) = bytes / 1_000_000
