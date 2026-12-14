package de.kalipocket.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.kalipocket.app.panic.PanicViewModel
import de.kalipocket.app.panic.summary

/**
 * Sicherheitsknopf: Nach einer Rückfrage beendet er alles in Kali, verschließt
 * den Tresor und löscht den Verlauf.
 */
@Composable
fun PanicButton(modifier: Modifier = Modifier) {
    val vm: PanicViewModel = viewModel()
    var confirm by remember { mutableStateOf(false) }
    val danger = MaterialTheme.colorScheme.error

    Box(modifier.size(40.dp).clip(CircleShape).background(danger.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        if (vm.running) {
            CircularProgressIndicator(Modifier.size(20.dp), color = danger, strokeWidth = 2.dp)
        } else {
            IconButton(onClick = { confirm = true }) {
                Icon(Icons.Filled.Shield, contentDescription = "Sicherheitsknopf", tint = danger)
            }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Alles beenden und Spuren löschen?") },
            text = {
                Text(
                    "Beendet alle Terminals, den Desktop und alle Dienste in Kali, verschließt den Tresor, " +
                        "löscht den Befehlsverlauf und leert die Zwischenablage. Nicht gespeicherte Arbeit geht verloren."
                )
            },
            confirmButton = {
                TextButton(onClick = { confirm = false; vm.run() }) { Text("Jetzt ausführen", color = danger) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Abbrechen") } },
        )
    }

    vm.report?.let { report ->
        AlertDialog(
            onDismissRequest = vm::dismissReport,
            title = { Text("Erledigt") },
            text = { Text(report.summary()) },
            confirmButton = { TextButton(onClick = vm::dismissReport) { Text("OK") } },
        )
    }
}
