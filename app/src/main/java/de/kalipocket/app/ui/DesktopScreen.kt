package de.kalipocket.app.ui

import android.content.ClipboardManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.Monitor
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import de.kalipocket.app.AppViewModel
import de.kalipocket.app.desktop.DesktopApp
import de.kalipocket.app.desktop.DesktopExtra
import de.kalipocket.app.desktop.MonitorPresentation
import de.kalipocket.app.desktop.DesktopManager
import de.kalipocket.app.desktop.DesktopState
import de.kalipocket.app.desktop.DesktopView
import de.kalipocket.app.desktop.Keysyms
import de.kalipocket.app.desktop.TerminalApp
import de.kalipocket.app.desktop.TouchMode
import de.kalipocket.app.desktop.installedDesktopApps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Grafischer Kali-Desktop: einrichten, starten und bedienen. */
@Composable
fun DesktopScreen(vm: AppViewModel) {
    LaunchedEffect(Unit) { vm.refreshPackages() }
    val desktop = vm.desktop
    val state = desktop.state
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        when {
            state == DesktopState.Running -> RunningDesktop(vm)
            state == DesktopState.Starting -> Message(vm, "Desktop startet …") { CircularProgressIndicator() }
            vm.packages == null -> Message(vm, "") {}
            vm.packages?.containsAll(DesktopManager.PACKAGES) == false -> Setup(vm)
            else -> Message(
                vm,
                (state as? DesktopState.Failed)?.let { "Der Desktop wurde beendet. ${it.message}" }
                    ?: "Dein Kali-Desktop mit Startmenü, Fenstern und Taskleiste. Der Bildschirm ist ein " +
                        "Trackpad: Wischen bewegt den Mauszeiger, Tippen klickt. Steckst du einen Monitor an, " +
                        "läuft der Desktop dort in voller Größe.",
            ) { Button(onClick = desktop::start) { Text("Desktop starten") } }
        }
    }
}

@Composable
private fun Message(vm: AppViewModel, text: String, action: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top)).padding(top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = vm::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") }
            Text("Desktop", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text, textAlign = TextAlign.Center)
            action()
        }
    }
}

/** Erste Einrichtung. Was angehakt ist, wird gleich mitinstalliert. */
@Composable
private fun Setup(vm: AppViewModel) {
    val rootfs = vm.env.rootfs
    val extras = remember { DesktopExtra.entries.filterNot { it.isInstalled(rootfs) } }
    val apps = remember { TerminalApp.entries.filterNot { it.isInstalled(rootfs) } }
    var chosenExtras by rememberSaveable { mutableStateOf(emptyList<DesktopExtra>()) }
    var chosenApps by rememberSaveable { mutableStateOf(emptyList<TerminalApp>()) }
    Message(
        vm,
        "Kali bekommt einmalig den XFCE-Desktop mit Dateimanager, Texteditor und Firefox, " +
            "etwa 1,2 GB. Die Installation läuft im Terminal. Geh danach hierher zurück.",
    ) {
        if (extras.isNotEmpty() || apps.isNotEmpty()) Column(Modifier.weight(1f, fill = false)) {
            Text("Auf Wunsch gleich mitinstallieren:", fontWeight = FontWeight.Bold)
            LazyColumn {
                items(extras, key = { it.name }) { extra ->
                    Choice(extra.label, extra.info, extra in chosenExtras) {
                        chosenExtras = if (it) chosenExtras + extra else chosenExtras - extra
                    }
                }
                items(apps, key = { it.name }) { app ->
                    Choice(app.label, app.info, app in chosenApps) {
                        chosenApps = if (it) chosenApps + app else chosenApps - app
                    }
                }
            }
        }
        Button(onClick = {
            vm.runInTerminal(
                DesktopExtra.installCommand(chosenExtras, chosenApps, DesktopManager.PACKAGES), execute = true,
            )
        }) { Text("Einrichten") }
    }
}

@Composable
private fun Choice(label: String, info: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheckedChange = null)
        Label(label, info)
    }
}

@Composable
private fun Label(label: String, info: String) {
    Column {
        Text(label, fontSize = 16.sp)
        Text(info, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RunningDesktop(vm: AppViewModel) {
    val desktop = vm.desktop
    var view by remember { mutableStateOf<DesktopView?>(null) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    // XFCE hat ein eigenes Startmenü. Die Liste hier ist die große Variante für Finger.
    var showApps by rememberSaveable { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }
    fun leave() { view?.hideKeyboard(); vm.back() }

    // Externer Monitor: Dort läuft das Bild, das Handy wird Trackpad und Tastatur.
    val context = LocalContext.current
    var monitor by remember { mutableStateOf<android.view.Display?>(null) }
    var useMonitor by rememberSaveable { mutableStateOf(true) }
    DisposableEffect(Unit) {
        val stop = MonitorPresentation.watch(context) { monitor = it }
        onDispose { stop() }
    }
    val onMonitor = monitor != null && useMonitor
    DisposableEffect(monitor, onMonitor) {
        val shown = if (onMonitor) MonitorPresentation.show(context, monitor!!, desktop) else null
        onDispose { shown?.dismiss() }
    }
    LaunchedEffect(view, onMonitor) { view?.showOnMonitor(onMonitor) }

    Column(Modifier.fillMaxSize().imePadding()) {
        if (!fullscreen) {
            Row(
                Modifier.fillMaxWidth().background(BarBackground).windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top)).padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BarButton(Icons.AutoMirrored.Filled.ArrowBack, "Zurück") { leave() }
                BarButton(Icons.Filled.Apps, "Programme") { view?.hideKeyboard(); showApps = !showApps }
                Spacer(Modifier.weight(1f))
                if (monitor != null) {
                    BarButton(Icons.Filled.Monitor, if (onMonitor) "Bild aufs Handy holen" else "Bild auf den Monitor") {
                        useMonitor = !useMonitor
                    }
                }
                BarButton(Icons.Filled.Keyboard, "Tastatur") { view?.showKeyboard() }
                BarButton(Icons.Filled.Fullscreen, "Vollbild") { showApps = false; fullscreen = true }
                BarButton(Icons.Filled.PowerSettingsNew, "Desktop beenden") { view?.hideKeyboard(); desktop.stop() }
                Box {
                    BarButton(Icons.Filled.MoreVert, "Erweiterte Einstellungen") { showAdvanced = true }
                    view?.let { v -> AdvancedMenu(v, showAdvanced, onMonitor) { showAdvanced = false } }
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx -> DesktopView(ctx, desktop).also { view = it } },
                onRelease = { if (view === it) view = null },
            )
            if (showApps) AppMenu(vm) { app -> desktop.launch(app); showApps = false }
        }
        if (!fullscreen) view?.let { DesktopKeys(it, desktop) }
    }
    BackHandler(enabled = fullscreen || showApps) { if (fullscreen) fullscreen = false else showApps = false }
}

@Composable
private fun BarButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(icon, label, tint = Color.White) }
}

/** Seltener gebrauchte Einstellungen: Fingerbedienung und Größe der Darstellung am Handy. */
@Composable
private fun AdvancedMenu(view: DesktopView, expanded: Boolean, onMonitor: Boolean, onClose: () -> Unit) {
    DropdownMenu(expanded, onDismissRequest = onClose) {
        Text(
            "Erweiterte Einstellungen", fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        if (onMonitor) {
            Text(
                "Mit Monitor ist das Handy immer ein Trackpad.", fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        } else {
            TouchMode.entries.forEach { mode ->
                DropdownMenuItem(
                    text = { Text(if (mode == TouchMode.Trackpad) "Finger: Trackpad (Standard)" else "Finger: direkt tippen") },
                    leadingIcon = {
                        Icon(if (mode == TouchMode.Touch) Icons.Filled.TouchApp else Icons.Filled.Mouse, null)
                    },
                    trailingIcon = { if (view.touchMode == mode) Text("✓") },
                    onClick = {
                        view.setChosenMode(mode)
                        Toast.makeText(view.context, mode.help, Toast.LENGTH_LONG).show()
                        onClose()
                    },
                )
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("Darstellung kleiner") },
                leadingIcon = { Icon(Icons.Filled.ZoomOut, null) },
                onClick = { view.changeZoom(larger = false) },
            )
            DropdownMenuItem(
                text = { Text("Darstellung größer") },
                leadingIcon = { Icon(Icons.Filled.ZoomIn, null) },
                onClick = { view.changeZoom(larger = true) },
            )
        }
    }
}

/** Alle installierten grafischen Programme zum Antippen, dazu Programme zum Nachinstallieren. */
@Composable
private fun AppMenu(vm: AppViewModel, onLaunch: (DesktopApp) -> Unit) {
    val apps by produceState<List<DesktopApp>?>(null) {
        value = withContext(Dispatchers.IO) { installedDesktopApps(vm.env.rootfs) }
    }
    val missing = remember { TerminalApp.entries.filterNot { it.isInstalled(vm.env.rootfs) } }
    val missingExtras = remember { DesktopExtra.entries.filterNot { it.isInstalled(vm.env.rootfs) } }
    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        item {
            Text("Programme", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp))
        }
        items(apps.orEmpty(), key = { it.name }) { app ->
            Row(
                Modifier.fillMaxWidth().clickable { onLaunch(app) }.padding(16.dp, 14.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (app.terminal) Icons.Filled.Terminal else Icons.Filled.DesktopWindows, null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(app.name, fontSize = 16.sp)
            }
        }
        items(missingExtras, key = { "extra-${it.name}" }) { extra ->
            InstallRow(extra.label, extra.info) {
                vm.runInTerminal(DesktopExtra.installCommand(listOf(extra)), execute = true)
            }
        }
        items(missing, key = { "install-${it.name}" }) { app ->
            InstallRow(app.label, app.info) {
                vm.runInTerminal(TerminalApp.installCommand(listOf(app)), execute = true)
            }
        }
        item {
            Text(
                "Weitere Programme installierst du im Terminal, zum Beispiel mit: apt install firefox-esr",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Composable
private fun InstallRow(label: String, info: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp, 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Download, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Label("Installieren: $label", info)
    }
}

/**
 * Tasten, die auf Handy-Tastaturen fehlen. ↑ und ↓ stehen an derselben Stelle übereinander.
 * "FENSTER" wechselt zwischen offenen Programmen.
 */
@Composable
private fun DesktopKeys(view: DesktopView, desktop: DesktopManager) {
    Column(
        Modifier.fillMaxWidth().background(BarBackground).padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val key = Modifier.weight(1f)
            Key("ESC", key) { view.sendKey(Keysyms.ESCAPE) }
            Key("TAB", key) { view.sendKey(Keysyms.TAB) }
            Key("STRG", key, active = view.ctrl) { view.ctrl = !view.ctrl }
            Key("ALT", key, active = view.alt) { view.alt = !view.alt }
            Key("↑", key, repeat = true) { view.sendKey(Keysyms.UP) }
            Key("ENTF", key, repeat = true) { view.sendKey(Keysyms.DELETE) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val key = Modifier.weight(1f)
            Key("FENSTER", key) { desktop.nextWindow() }
            Key("EINF.", key) {
                val clip = view.context.getSystemService(ClipboardManager::class.java).primaryClip
                if (clip != null && clip.itemCount > 0) view.sendText(clip.getItemAt(0).coerceToText(view.context))
            }
            Key("↵", key, repeat = true) { view.sendKey(Keysyms.RETURN) }
            Key("←", key, repeat = true) { view.sendKey(Keysyms.LEFT) }
            Key("↓", key, repeat = true) { view.sendKey(Keysyms.DOWN) }
            Key("→", key, repeat = true) { view.sendKey(Keysyms.RIGHT) }
        }
    }
}
