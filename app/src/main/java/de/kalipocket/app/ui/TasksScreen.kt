package de.kalipocket.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.kalipocket.app.AppViewModel
import de.kalipocket.app.Screen
import de.kalipocket.app.desktop.DesktopState
import de.kalipocket.app.tasks.KaliProcess
import de.kalipocket.app.tasks.Owner
import de.kalipocket.app.tasks.TaskManager
import de.kalipocket.app.terminal.TerminalTab
import de.kalipocket.app.ui.components.KpCard
import de.kalipocket.app.ui.components.ScreenHeader
import de.kalipocket.app.ui.icons.KpIcons
import de.kalipocket.app.ui.theme.Danger
import de.kalipocket.app.ui.theme.Success
import de.kalipocket.app.ui.theme.TextSecondary
import de.kalipocket.app.ui.theme.TextTertiary
import de.kalipocket.app.ui.theme.Warning

/**
 * Task-Manager: vorne, was offen ist (Terminals, Desktop, Hintergrund) mit
 * Öffnen und Beenden. Unter „Erweitert“ alle Prozesse mit Signalen.
 */
@Composable
fun TasksScreen(vm: AppViewModel) {
    val tasks = vm.tasks
    LaunchedEffect(Unit) { tasks.watch(intervalMs = 1_500) }
    val overview = tasks.overview
    val tabs = vm.terminals.tabs.toList()
    val desktopOn = vm.desktop.isActive
    val background = overview.background
    var confirmAll by remember { mutableStateOf(false) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    val nothing = tabs.isEmpty() && !desktopOn && background.isEmpty()

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScreenHeader("Task-Manager", vm::back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(summary(tabs.size, desktopOn, background.size), fontSize = 14.sp, color = TextSecondary)

            if (tabs.isNotEmpty()) {
                Section("Terminals")
                tabs.forEach { tab -> TabRow(vm, tab) }
            }

            if (desktopOn) {
                Section("Desktop")
                val programs = overview.desktopPrograms.map { it.name }.distinct()
                TaskRow(
                    icon = KpIcons.Desktop,
                    title = "Desktop",
                    subtitle = when {
                        vm.desktop.state == DesktopState.Starting -> "startet …"
                        programs.isEmpty() -> "läuft, keine Programme offen"
                        else -> "offen: " + programs.joinToString(", ")
                    },
                    running = true,
                    stopping = overview.of(Owner.Desktop).any { it.pid in tasks.stopping },
                    onOpen = { vm.open(Screen.Desktop) },
                    onStop = { vm.runTask { stopDesktop() } },
                )
            }

            if (background.isNotEmpty()) {
                Section("Im Hintergrund")
                Text(
                    "Läuft weiter, obwohl kein Terminal mehr dazu offen ist, z. B. Dienste oder mit nohup gestartete Befehle.",
                    fontSize = 13.sp, color = TextSecondary,
                )
                background.forEach { process ->
                    TaskRow(
                        icon = KpIcons.Server,
                        title = process.name,
                        subtitle = process.command,
                        running = !process.isStopped,
                        stopping = process.pid in tasks.stopping,
                        onStop = { vm.runTask { stopProcess(process.pid) } },
                    )
                }
                if (background.size > 1) {
                    OutlinedButton(onClick = { vm.runTask { stopBackground() } }) { Text("Alle im Hintergrund beenden") }
                }
            }

            if (nothing) {
                KpCard {
                    Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(KpIcons.Tasks, null, tint = Success, modifier = Modifier.size(32.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Alles geschlossen", fontWeight = FontWeight.Bold)
                        Text("Kein Terminal, kein Desktop, nichts im Hintergrund.", fontSize = 13.sp, color = TextSecondary)
                    }
                }
            } else {
                OutlinedButton(
                    onClick = { confirmAll = true },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                ) {
                    Icon(KpIcons.Stop, null, tint = Danger, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Alles beenden", color = Danger)
                }
            }

            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { advanced = !advanced }
                    .padding(top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Erweitert", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(if (advanced) "ausblenden" else "alle Prozesse zeigen", fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            }
            if (advanced) ProcessList(vm)
        }
    }

    if (confirmAll) {
        AlertDialog(
            onDismissRequest = { confirmAll = false },
            title = { Text("Alles in Kali beenden?") },
            text = {
                Text(
                    "Schließt alle Terminals und SSH-Verbindungen, den Desktop und alles im Hintergrund. " +
                        "Programme bekommen drei Sekunden, um sauber zu beenden. Tresor und Verlauf bleiben, wie sie sind.",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmAll = false; vm.runTask { stopAll() } }) {
                    Text("Alles beenden", color = Danger)
                }
            },
            dismissButton = { TextButton(onClick = { confirmAll = false }) { Text("Abbrechen") } },
        )
    }
}

private fun summary(tabs: Int, desktop: Boolean, background: Int): String {
    val parts = buildList {
        if (tabs > 0) add(if (tabs == 1) "1 Terminal" else "$tabs Terminals")
        if (desktop) add("der Desktop")
        if (background > 0) add(if (background == 1) "1 Prozess im Hintergrund" else "$background Prozesse im Hintergrund")
    }
    return when (parts.size) {
        0 -> "In Kali läuft gerade nichts."
        1 -> "Offen: ${parts[0]}."
        else -> "Offen: " + parts.dropLast(1).joinToString(", ") + " und " + parts.last() + "."
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun TabRow(vm: AppViewModel, tab: TerminalTab) {
    val tasks = vm.tasks
    val activity = tasks.overview.activityOf(tab.number)
    val ssh = tasks.overview.of(Owner.Tab(tab.number)).firstOrNull { it.name == "ssh" }
    TaskRow(
        icon = if (ssh != null) KpIcons.Server else KpIcons.Terminal,
        title = if (ssh != null) "SSH (Tab ${tab.number})" else "Terminal ${tab.number}",
        subtitle = when {
            tab.finished -> "Shell beendet, Tab noch offen"
            activity != null -> "läuft: " + activity.command
            else -> "wartet auf Eingabe"
        },
        running = !tab.finished,
        stopping = tab.number in tasks.closingTabs,
        onOpen = { vm.openTerminalTab(tab) },
        onStop = { vm.runTask { closeTab(tab) } },
        stopLabel = if (tab.finished) "Schließen" else "Beenden",
    )
}

/** Eine Zeile vorne: Punkt für den Zustand, Titel, Untertitel, Öffnen und Beenden. */
@Composable
private fun TaskRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    running: Boolean,
    stopping: Boolean,
    onStop: () -> Unit,
    onOpen: (() -> Unit)? = null,
    stopLabel: String = "Beenden",
) {
    KpCard(onClick = onOpen) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(26.dp))
                Box(
                    Modifier.align(Alignment.BottomEnd).size(9.dp).clip(CircleShape)
                        .background(if (stopping) Warning else if (running) Success else TextTertiary),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (stopping) "wird beendet …" else subtitle,
                    fontSize = 13.sp, color = TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = onStop, enabled = !stopping) {
                Text(stopLabel, color = if (stopping) TextTertiary else Danger)
            }
        }
    }
}

/** Alle Prozesse mit PID, Zugehörigkeit und Speicher. Tippen öffnet die Signale. */
@Composable
private fun ProcessList(vm: AppViewModel) {
    val overview = vm.tasks.overview
    val total = overview.processes.sumOf { it.memoryKb }
    Text(
        "${overview.processes.size} Prozesse, zusammen ${mb(total)} Arbeitsspeicher. Tippe auf einen Prozess für Signale.",
        fontSize = 13.sp, color = TextSecondary,
    )
    KpCard {
        overview.processes.forEach { process ->
            ProcessLine(vm, process, ownerLabel(overview.owners[process.pid]))
        }
    }
}

@Composable
private fun ProcessLine(vm: AppViewModel, process: KaliProcess, owner: String) {
    var menu by remember { mutableStateOf(false) }
    val stopping = process.pid in vm.tasks.stopping
    Box {
        Row(
            Modifier.fillMaxWidth().clickable { menu = true }.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    process.name + if (process.isStopped) "  (angehalten)" else "",
                    fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (process.isProot) TextSecondary else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    process.command, fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = TextTertiary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(if (stopping) "beendet …" else "PID ${process.pid}", fontSize = 12.sp, color = TextSecondary)
                Text("$owner · ${mb(process.memoryKb)}", fontSize = 12.sp, color = TextTertiary)
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            Text(
                "${process.name} (PID ${process.pid})",
                color = TextSecondary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            DropdownMenuItem(
                text = { Text("Beenden mit allem, was er gestartet hat") },
                onClick = { menu = false; vm.runTask { stopProcess(process.pid) } },
            )
            TaskManager.Signal.entries.forEach { signal ->
                DropdownMenuItem(
                    text = { Text(signal.label) },
                    onClick = { menu = false; vm.tasks.signal(process.pid, signal); vm.runTask { refresh() } },
                )
            }
        }
    }
}

private fun ownerLabel(owner: Owner?): String = when (owner) {
    is Owner.Tab -> "Tab ${owner.number}"
    Owner.Desktop -> "Desktop"
    Owner.Background, null -> "Hintergrund"
}

private fun mb(kb: Long): String = if (kb < 1024) "$kb KB" else "${(kb + 512) / 1024} MB"
