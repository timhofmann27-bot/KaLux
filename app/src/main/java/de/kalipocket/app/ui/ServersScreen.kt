package de.kalipocket.app.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.kalipocket.app.AppViewModel
import de.kalipocket.app.servers.Server
import de.kalipocket.app.servers.ServersViewModel
import de.kalipocket.app.servers.SshInfo
import de.kalipocket.app.servers.SshKeys
import de.kalipocket.app.ui.components.KpCard
import de.kalipocket.app.ui.components.ScreenHeader
import de.kalipocket.app.ui.icons.KpIcons
import de.kalipocket.app.ui.theme.Accent
import de.kalipocket.app.ui.theme.TextPrimary
import de.kalipocket.app.ui.theme.TextSecondary

/**
 * Server & SSH: gespeicherte Server, antippen verbindet per SSH in einem eigenen
 * Terminal-Tab. Vorne nur Liste, Hinzufügen und der eigene Schlüssel; Port,
 * Schlüsselwahl und die SSH-Konfiguration stehen unter „Erweitert“.
 */
@Composable
fun ServersScreen(app: AppViewModel) {
    val vm: ServersViewModel = viewModel()
    // Nach Schlüssel-Erzeugung oder Installation im Terminal neu lesen.
    LaunchedEffect(Unit) { vm.refresh() }
    var editing by remember { mutableStateOf<Server?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Server?>(null) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    val ssh = vm.ssh

    fun connect(server: Server) =
        app.runInTerminal(server.sshCommand(ssh.clientInstalled), execute = true, newTab = true)

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScreenHeader("Server & SSH", onBack = app::back)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!app.kaliInstalled) {
                Hint("Installiere zuerst Kali. SSH läuft im Kali-Terminal.")
                return@Column
            }
            Hint(
                "Tippe einen Server an, um dich per SSH zu verbinden. Passwörter gibst du im Terminal ein, " +
                    "KaliPocket speichert sie nicht. Tailscale-Adressen gehen, solange Tailscale auf dem Handy läuft."
            )

            if (vm.servers.isEmpty()) {
                KpCard { Text("Noch keine Server gespeichert.", color = TextSecondary, modifier = Modifier.padding(18.dp)) }
            }
            vm.servers.forEach { server ->
                ServerCard(
                    server,
                    canCopyKey = server.keyFile.ifEmpty { SshKeys.DEFAULT } in ssh.privateKeys,
                    onConnect = { connect(server) },
                    onEdit = { editing = server },
                    onCopyKey = {
                        val key = server.keyFile.ifEmpty { SshKeys.DEFAULT }
                        app.runInTerminal(server.copyIdCommand(key, ssh.clientInstalled), execute = true, newTab = true)
                    },
                    onDelete = { deleting = server },
                )
            }
            Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Server hinzufügen")
            }

            KeyCard(ssh) { app.runInTerminal(SshKeys.GENERATE_COMMAND, execute = true) }

            TextButton(onClick = { advanced = !advanced }) {
                Text(if (advanced) "Erweitert ausblenden" else "Erweitert")
            }
            if (advanced) {
                Hint(
                    "Port und eigener Schlüssel lassen sich beim Bearbeiten eines Servers einstellen. " +
                        "Für Sprungserver, Weiterleitungen und Ähnliches gibt es die SSH-Konfiguration."
                )
                OutlinedButton(
                    onClick = {
                        app.runInTerminal("mkdir -p /root/.ssh && nano /root/.ssh/config", execute = true, newTab = true)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("SSH-Konfiguration bearbeiten") }
                if (!ssh.clientInstalled) Hint("Der SSH-Client fehlt noch in Kali. Er wird beim ersten Verbinden installiert.")
            }
        }
    }

    if (adding || editing != null) {
        ServerDialog(
            initial = editing,
            keys = ssh.privateKeys,
            onDismiss = { adding = false; editing = null },
        ) { server ->
            vm.save(server, replacing = editing)
            adding = false
            editing = null
        }
    }
    deleting?.let { server ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("${server.name} entfernen?") },
            text = { Text("Nur der Eintrag in KaliPocket verschwindet. Am Server und an deinen Schlüsseln ändert sich nichts.") },
            confirmButton = { TextButton(onClick = { vm.remove(server); deleting = null }) { Text("Entfernen") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun ServerCard(
    server: Server,
    canCopyKey: Boolean,
    onConnect: () -> Unit,
    onEdit: () -> Unit,
    onCopyKey: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    KpCard(onClick = onConnect) {
        Row(
            Modifier.fillMaxWidth().padding(start = 18.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(KpIcons.Server, null, tint = Accent, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(server.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text(server.address, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            Column {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Mehr", tint = TextSecondary) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Bearbeiten") }, onClick = { menu = false; onEdit() })
                    if (canCopyKey) {
                        DropdownMenuItem(
                            text = { Text("Schlüssel auf Server übertragen") },
                            onClick = { menu = false; onCopyKey() },
                        )
                    }
                    DropdownMenuItem(text = { Text("Entfernen") }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

/** Eigener SSH-Schlüssel: erzeugen oder den öffentlichen Teil kopieren. */
@Composable
private fun KeyCard(ssh: SshInfo, onGenerate: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    KpCard {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Dein SSH-Schlüssel", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            val key = ssh.publicKey
            if (key == null) {
                Hint(
                    "Mit einem Schlüssel meldest du dich ohne Passwort an. Das Terminal fragt nach einer " +
                        "Passphrase, Enter lässt sie leer."
                )
                OutlinedButton(onClick = onGenerate) { Text("Schlüssel erzeugen") }
            } else {
                Text(
                    key, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace,
                    color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Hint("Übertrage ihn über das Menü eines Servers oder kopiere ihn, z. B. für GitHub.")
                OutlinedButton(onClick = {
                    clipboard.setText(AnnotatedString(key))
                    Toast.makeText(context, "Öffentlicher Schlüssel kopiert", Toast.LENGTH_SHORT).show()
                }) { Text("Öffentlichen Schlüssel kopieren") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerDialog(initial: Server?, keys: List<String>, onDismiss: () -> Unit, onSave: (Server) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var host by rememberSaveable { mutableStateOf(initial?.host.orEmpty()) }
    var user by rememberSaveable { mutableStateOf(initial?.user ?: "root") }
    var port by rememberSaveable { mutableStateOf((initial?.port ?: 22).toString()) }
    var keyFile by rememberSaveable { mutableStateOf(initial?.keyFile.orEmpty()) }
    var advanced by rememberSaveable { mutableStateOf(initial != null && (initial.port != 22 || initial.keyFile.isNotEmpty())) }
    val server = Server(
        name.trim().ifEmpty { host.trim() }, user.trim(), host.trim(),
        port.trim().toIntOrNull() ?: 0, keyFile.trim(),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Server hinzufügen" else "Server bearbeiten") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Adresse oder IP", host, KeyboardType.Uri) { host = it }
                Field("Benutzer", user, KeyboardType.Uri) { user = it }
                Field("Name (freiwillig)", name) { name = it }
                TextButton(onClick = { advanced = !advanced }) {
                    Text(if (advanced) "Erweitert ausblenden" else "Erweitert")
                }
                if (advanced) {
                    Field("Port", port, KeyboardType.Number) { port = it.filter(Char::isDigit).take(5) }
                    Field("Schlüssel (leer = Standard)", keyFile, KeyboardType.Uri) { keyFile = it }
                    if (keys.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            keys.forEach { key ->
                                FilterChip(
                                    selected = keyFile == key,
                                    onClick = { keyFile = if (keyFile == key) "" else key },
                                    label = { Text(key.substringAfterLast('/')) },
                                )
                            }
                        }
                    }
                }
                if (host.isNotBlank() && !server.isValid) {
                    Text(
                        "Bitte prüfe die Angaben. Leerzeichen und Sonderzeichen wie ; oder \$ sind nicht erlaubt.",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(server) }, enabled = server.isValid) { Text("Speichern") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

@Composable
private fun Field(label: String, value: String, type: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type, autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
}
