package de.kalipocket.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import de.kalipocket.app.AppViewModel
import de.kalipocket.app.launcher.LauncherMode

/** Einstellung „Als Startbildschirm verwenden“, gehört unter „Erweitert“. */
@Composable
fun LauncherSettings(vm: AppViewModel) {
    val context = LocalContext.current
    var isDefault by remember { mutableStateOf(LauncherMode.isDefaultHome(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { isDefault = LauncherMode.isDefaultHome(context) }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Als Startbildschirm verwenden", fontWeight = FontWeight.Bold)
                    Text(
                        "Die Home-Taste führt dann zu KaliPocket statt zum Xiaomi-Startbildschirm. " +
                            "Deine Android-Apps findest du in der App-Liste. Die Navigationsleiste bleibt sichtbar.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(vm.launcherMode, { vm.switchLauncherMode(it) })
            }
            if (vm.launcherMode) {
                Text(
                    if (isDefault) "✓ KaliPocket ist dein Startbildschirm."
                    else "Noch nicht aktiv: Wähle KaliPocket als Standard-Startbildschirm.",
                    fontSize = 13.sp,
                    color = if (isDefault) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!isDefault) OutlinedButton(onClick = { LauncherMode.chooseDefault(context) }) { Text("Auswählen") }
                    OutlinedButton(onClick = { vm.switchLauncherMode(false) }) { Text("Zurück zum Xiaomi-Startbildschirm") }
                }
            }
        }
    }
}
