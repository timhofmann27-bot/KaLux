package de.kalipocket.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.kalipocket.app.AppViewModel
import de.kalipocket.app.tools.ToolBundle
import de.kalipocket.app.tools.ToolCategory

/** Werkzeuge in drei Stufen installieren. Einzelne Pakete stehen unter "Erweiterte Einstellungen". */
@Composable
fun PackagesScreen(vm: AppViewModel) {
    LaunchedEffect(Unit) { vm.refreshPackages() }
    val freeGb = remember { vm.env.rootfs.usableSpace / 1_000_000_000 }
    var confirm by remember { mutableStateOf<ToolBundle?>(null) }
    fun install(bundle: ToolBundle) = vm.runInTerminal(bundle.installCommand, execute = true)

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = vm::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") }
            Text("Pakete", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            "Wähle, wie viele Werkzeuge du möchtest. Die Installation läuft im Terminal, am besten im WLAN " +
                "und am Ladekabel. Auf dem Handy sind $freeGb GB frei.",
            fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ToolBundle.entries.forEach { bundle ->
            BundleCard(
                bundle,
                installed = vm.packages?.contains(bundle.metaPackage),
                enoughSpace = freeGb > bundle.diskGb,
            ) { if (bundle == ToolBundle.Everything) confirm = bundle else install(bundle) }
        }
        OutlinedButton(
            onClick = { vm.openTools(ToolCategory.Packages) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Erweiterte Einstellungen") }
    }

    confirm?.let { bundle ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Wirklich alles installieren?") },
            text = {
                Text(
                    "Das lädt etwa ${bundle.downloadGb} GB und belegt danach rund ${bundle.diskGb} GB. " +
                        "Für die meisten Aufgaben reicht das Standardpaket."
                )
            },
            confirmButton = { TextButton(onClick = { confirm = null; install(bundle) }) { Text("Alles installieren") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Abbrechen") } },
        )
    }
}

/** [installed] ist null, solange der Paketstatus noch gelesen wird. */
@Composable
private fun BundleCard(bundle: ToolBundle, installed: Boolean?, enoughSpace: Boolean, onInstall: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(bundle.label, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(bundle.summary, fontSize = 14.sp)
            Text(
                "Bis zu ${bundle.downloadGb} GB Download, ${bundle.diskGb} GB Speicher",
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            when {
                installed == true -> Text("✓ installiert", color = MaterialTheme.colorScheme.secondary)
                !enoughSpace -> Text("Zu wenig Speicher frei", color = MaterialTheme.colorScheme.error)
                else -> Button(onInstall, Modifier.fillMaxWidth(), enabled = installed == false) { Text("Installieren") }
            }
        }
    }
}
