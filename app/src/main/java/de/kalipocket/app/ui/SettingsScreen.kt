package de.kalipocket.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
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
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import de.kalipocket.app.AppViewModel
import de.kalipocket.app.KaliApp
import de.kalipocket.app.Screen
import de.kalipocket.app.status.ScanSchedule
import de.kalipocket.app.status.StatusViewModel

/** Einstellungen mit Akku-Assistent, damit HyperOS laufende Befehle nicht anhält. */
@Composable
fun SettingsScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val app = context.applicationContext as KaliApp
    var batteryFree by remember { mutableStateOf(isBatteryUnrestricted(context)) }
    var notifications by remember { mutableStateOf(areNotificationsOn(context)) }
    var keepAwake by remember { mutableStateOf(app.keepCpuAwake) }
    var confirmReinstall by remember { mutableStateOf(false) }
    // Nach der Rückkehr aus den Android-Einstellungen neu prüfen.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        batteryFree = isBatteryUnrestricted(context)
        notifications = areNotificationsOn(context)
    }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = vm::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") }
            Text("Einstellungen", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }

        // Vorläufiger Platz, bis der neue Startbildschirm Statusleiste, Knopf und Tresor-Kachel zeigt.
        Text("Sicherheit", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        SecurityStatusBar()
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PanicButton()
            OutlinedButton(onClick = { vm.open(Screen.Vault) }) { Text("Tresor") }
        }
        PortScanSetting()

        Text("Im Hintergrund weiterlaufen", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(
            "Solange ein Terminal offen ist, hält eine Benachrichtigung KaliPocket wach. " +
                "Damit HyperOS die App trotzdem nicht anhält, geh diese Schritte einmal durch.",
            fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SettingCard(
            "1. Benachrichtigungen", "Zeigt laufende Terminals und lässt dich alle auf einmal beenden.",
            done = notifications,
        ) { openNotificationSettings(context) }
        SettingCard(
            "2. Akku-Optimierung", "Nimmt KaliPocket von der Akku-Optimierung von Android aus.",
            done = batteryFree,
        ) { requestBatteryExemption(context) }
        SettingCard(
            "3. HyperOS-Energiesparen",
            "Öffnet die App-Info. Tippe dort auf den Akku-Eintrag und wähle „Keine Beschränkungen“. " +
                "Den Stand kann die App nicht auslesen.",
            done = null,
        ) { openFirst(context) }
        SettingCard(
            "4. In der App-Übersicht sperren",
            "Öffne die letzten Apps, halte KaliPocket gedrückt und tippe auf das Schloss. " +
                "Dann beendet „Alle schließen“ die App nicht.",
            done = null,
        )
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Bei ausgeschaltetem Bildschirm weiterrechnen", fontWeight = FontWeight.Bold)
                    Text(
                        "Für lange Scans. Kostet Akku, solange ein Terminal offen ist.",
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(keepAwake, { keepAwake = it; app.keepCpuAwake = it })
            }
        }

        Text("Erweitert", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
        LauncherSettings(vm)

        Text("Kali", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
        OutlinedButton(onClick = { confirmReinstall = true }) { Text("Kali neu installieren") }
    }

    if (confirmReinstall) {
        AlertDialog(
            onDismissRequest = { confirmReinstall = false },
            title = { Text("Kali neu installieren?") },
            text = { Text("Alle installierten Tools und deine Dateien in Kali werden gelöscht. Das lässt sich nicht rückgängig machen.") },
            confirmButton = {
                TextButton(onClick = { confirmReinstall = false; vm.reinstall() }) {
                    Text("Löschen und neu installieren", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmReinstall = false }) { Text("Abbrechen") } },
        )
    }
}

/** [done] ist null, wenn die App den Stand nicht auslesen kann. */
@Composable
private fun SettingCard(title: String, text: String, done: Boolean?, onOpen: (() -> Unit)? = null) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (done == true) "✓ $title" else title,
                fontWeight = FontWeight.Bold,
                color = if (done == true) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
            )
            Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (onOpen != null && done != true) {
                OutlinedButton(onClick = onOpen) { Text("Öffnen") }
            }
        }
    }
}

private fun isBatteryUnrestricted(context: Context) =
    context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

private fun areNotificationsOn(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled()

private fun packageUri(context: Context) = Uri.parse("package:${context.packageName}")

/** Öffnet die erste Seite, die es auf diesem Gerät gibt, sonst die App-Info. */
private fun openFirst(context: Context, vararg intents: Intent) {
    val appInfo = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(context))
    for (intent in listOf(*intents, appInfo)) {
        // ActivityNotFoundException oder SecurityException bei gesperrten Herstellerseiten
        if (runCatching { context.startActivity(intent) }.isSuccess) return
    }
}

private fun openNotificationSettings(context: Context) = openFirst(
    context,
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
)

// Android zeigt dafür einen eigenen Dialog, die Entscheidung bleibt beim Nutzer.
@SuppressLint("BatteryLife")
private fun requestBatteryExemption(context: Context) =
    openFirst(context, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, packageUri(context)))

/** Abstand der automatischen Port-Prüfung, mit Hinweis auf nc-Listener. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PortScanSetting() {
    val status: StatusViewModel = viewModel()
    Text("Offene Dienste automatisch prüfen", fontWeight = FontWeight.Bold)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ScanSchedule.OPTIONS.forEach { seconds ->
            FilterChip(
                selected = status.autoScanSeconds == seconds,
                onClick = { status.setAutoScan(seconds) },
                label = { Text(ScanSchedule.label(seconds)) },
            )
        }
    }
    Text(
        "Die Prüfung klopft kurz an jeden Port. Ein Listener, der nur eine Verbindung annimmt (z. B. nc -l), " +
            "kann sich dadurch beenden. Solange im Terminal ein Programm läuft, pausiert die Automatik deshalb.",
        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
