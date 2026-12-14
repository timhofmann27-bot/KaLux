package de.kalipocket.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.kalipocket.app.AppViewModel
import de.kalipocket.app.vault.PinRules
import de.kalipocket.app.vault.VaultManager
import de.kalipocket.app.vault.VaultState
import de.kalipocket.app.vault.VaultViewModel

/** Tresor-Ordner /root/Tresor: anlegen, mit PIN öffnen, verschließen. */
@Composable
fun VaultScreen(app: AppViewModel) {
    val vm: VaultViewModel = viewModel()
    var advanced by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    // Hinweise vom letzten Besuch nicht wieder anzeigen.
    LaunchedEffect(Unit) { vm.clearMessage() }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = app::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") }
            Text("Tresor", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())

        when {
            !app.kaliInstalled -> Hint("Installiere zuerst Kali. Der Tresor ist ein Ordner darin.")
            vm.state == VaultState.NotSetUp -> SetUp(vm)
            vm.state == VaultState.Locked -> Locked(vm)
            else -> Opened(vm, app)
        }

        vm.message?.let { Text(it, color = MaterialTheme.colorScheme.secondary) }

        if (vm.state != VaultState.NotSetUp) {
            TextButton(onClick = { advanced = !advanced }) {
                Text(if (advanced) "Erweitert ausblenden" else "Erweitert")
            }
            if (advanced) {
                if (vm.state == VaultState.Open) ChangePin(vm)
                OutlinedButton(onClick = { confirmReset = true }, enabled = !vm.busy) {
                    Text("Tresor löschen", color = MaterialTheme.colorScheme.error)
                }
                Hint("PIN vergessen? Dann bleibt nur, den Tresor samt Inhalt zu löschen.")
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Tresor löschen?") },
            text = { Text("Alle Dateien im Tresor werden endgültig gelöscht. Das lässt sich nicht rückgängig machen.") },
            confirmButton = {
                TextButton(onClick = { confirmReset = false; vm.reset() }) {
                    Text("Endgültig löschen", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun SetUp(vm: VaultViewModel) {
    var pin by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    Hint(
        "Ein verschlüsselter Ordner für Zugangsdaten und Berichte. In Kali liegt er unter ${vm.path}, " +
            "solange er offen ist. Ohne die PIN kommt niemand an den Inhalt, auch du nicht."
    )
    PinField("PIN (mindestens ${PinRules.MIN_LENGTH} Ziffern)", pin) { pin = it }
    PinField("PIN wiederholen", repeat) { repeat = it }
    Button(onClick = { vm.setUp(pin, repeat) }, enabled = !vm.busy) { Text("Tresor anlegen") }
}

@Composable
private fun Locked(vm: VaultViewModel) {
    var pin by remember { mutableStateOf("") }
    Hint("Der Tresor ist verschlossen.")
    PinField("PIN", pin) { pin = it }
    Button(onClick = { vm.open(pin); pin = "" }, enabled = !vm.busy && pin.isNotEmpty()) { Text("Öffnen") }
}

@Composable
private fun Opened(vm: VaultViewModel, app: AppViewModel) {
    Hint(
        "Der Tresor ist offen: ${vm.path}. Er schließt sich von selbst, wenn KaliPocket " +
            "${VaultManager.AUTO_CLOSE_MINUTES} Minuten im Hintergrund war."
    )
    Button(onClick = vm::close, enabled = !vm.busy) { Text("Verschließen") }
    OutlinedButton(onClick = { app.runInTerminal("cd ${vm.path} && ls -la", execute = true) }) {
        Text("Im Terminal öffnen")
    }
}

@Composable
private fun ChangePin(vm: VaultViewModel) {
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    Text("PIN ändern", fontWeight = FontWeight.Bold)
    PinField("Alte PIN", old) { old = it }
    PinField("Neue PIN", new) { new = it }
    PinField("Neue PIN wiederholen", repeat) { repeat = it }
    OutlinedButton(onClick = { vm.changePin(old, new, repeat); old = ""; new = ""; repeat = "" }, enabled = !vm.busy) {
        Text("PIN ändern")
    }
}

@Composable
private fun PinField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { text -> onChange(text.filter { it in '0'..'9' }.take(PinRules.MAX_LENGTH)) },
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Hint(text: String) {
    Text(text, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
