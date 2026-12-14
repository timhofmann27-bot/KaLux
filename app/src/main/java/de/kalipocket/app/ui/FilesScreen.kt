package de.kalipocket.app.ui

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.kalipocket.app.AppViewModel
import de.kalipocket.app.files.Entry
import de.kalipocket.app.files.FilesViewModel
import de.kalipocket.app.files.Place
import de.kalipocket.app.files.TextDoc
import de.kalipocket.app.files.Volume
import de.kalipocket.app.ui.components.ScreenHeader
import de.kalipocket.app.ui.icons.KpIcons
import de.kalipocket.app.ui.theme.Accent
import de.kalipocket.app.ui.theme.Danger
import de.kalipocket.app.ui.theme.Hairline
import de.kalipocket.app.ui.theme.Ink
import de.kalipocket.app.ui.theme.Surface1
import de.kalipocket.app.ui.theme.Surface2
import de.kalipocket.app.ui.theme.TextPrimary
import de.kalipocket.app.ui.theme.TextSecondary
import de.kalipocket.app.ui.theme.TextTertiary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Was ein Dialog gerade abfragt. */
private sealed interface Ask {
    data object NewFolder : Ask
    data object NewFile : Ask
    data class Rename(val item: Place) : Ask
    data class Delete(val items: List<Place>) : Ask
}

/**
 * Dateimanager für Kali und den Handy-Speicher. Vorne das Übliche
 * (Ordner öffnen, Kopieren, Verschieben, Umbenennen, Löschen, im Terminal
 * öffnen), seltenes wie versteckte Dateien und die Kali-Wurzel im Menü.
 */
@Composable
fun FilesScreen(app: AppViewModel) {
    val vm: FilesViewModel = viewModel()
    val context = LocalContext.current
    var ask by remember { mutableStateOf<Ask?>(null) }
    var phoneAccess by remember { mutableStateOf(vm.hasPhoneAccess(context)) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        phoneAccess = vm.hasPhoneAccess(context)
        vm.refresh()
    }
    val askPhone = {
        permission.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE))
    }

    LaunchedEffect(Unit) { vm.refresh() }
    vm.message?.let { text ->
        LaunchedEffect(text) {
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            vm.message = null
        }
    }
    BackHandler { if (!vm.back()) app.back() }

    val doc = vm.doc
    if (doc != null) {
        TextEditor(doc, vm, onTerminal = { app.runInTerminal(vm.editCommand(doc.place), execute = true) })
        return
    }

    Column(Modifier.fillMaxSize().background(Ink).windowInsetsPadding(WindowInsets.navigationBars)) {
        ScreenHeader("Dateien", onBack = { if (!vm.back()) app.back() }) {
            HeaderButton(Icons.Outlined.CreateNewFolder, "Neuer Ordner") { ask = Ask.NewFolder }
            Spacer(Modifier.width(8.dp))
            MoreMenu(vm, onNewFile = { ask = Ask.NewFile })
        }
        VolumeTabs(vm.place) { vm.switchTo(it) }
        Breadcrumbs(vm.place) { vm.go(it) }
        Box(Modifier.height(2.dp).fillMaxWidth()) {
            if (vm.loading || vm.busy != null) LinearProgressIndicator(Modifier.fillMaxWidth())
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                vm.place.volume == Volume.Kali && !app.kaliInstalled ->
                    EmptyHint("Kali ist noch nicht installiert.")
                vm.place.volume == Volume.Phone && !phoneAccess -> PhoneAccess(askPhone)
                vm.error != null -> EmptyHint(vm.error!!)
                vm.entries.isEmpty() && !vm.loading -> EmptyHint("Dieser Ordner ist leer.")
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    items(vm.entries, key = { it.place.path }) { entry ->
                        EntryRow(
                            entry,
                            selected = entry.place in vm.selection,
                            onClick = {
                                if (vm.selection.isNotEmpty()) vm.toggleSelect(entry) else vm.open(entry, context)
                            },
                            onLongClick = { vm.toggleSelect(entry) },
                        )
                    }
                }
            }
        }

        vm.busy?.let {
            Text(
                it, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            )
        }

        val clip = vm.clip
        when {
            vm.selection.isNotEmpty() -> SelectionBar(
                count = vm.selection.size,
                onCopy = { vm.pick(move = false) },
                onMove = { vm.pick(move = true) },
                onRename = vm.selection.singleOrNull()?.let { item -> { ask = Ask.Rename(item) } },
                onDelete = { ask = Ask.Delete(vm.selection.toList()) },
                onShare = { vm.share(vm.selection.toList(), context) },
                onOpenWith = vm.selection.singleOrNull()?.let { item -> { vm.openWith(item, context) } },
                onTerminal = vm.selection.singleOrNull()?.let { item ->
                    { app.runInTerminal(if (vm.fs.isDirectory(item)) vm.cdCommand(item) else vm.editCommand(item), execute = true) }
                },
                onSelectAll = vm::selectAll,
                onClear = { vm.selection.clear() },
            )
            clip != null -> PasteBar(
                text = "${clip.items.size} ${if (clip.items.size == 1) "Eintrag" else "Einträge"} " +
                    if (clip.move) "verschieben" else "kopieren",
                enabled = vm.busy == null,
                onPaste = vm::paste,
                onCancel = vm::cancelClip,
            )
            else -> FolderBar(
                enabled = vm.place.volume == Volume.Kali || phoneAccess,
                onTerminal = { app.runInTerminal(vm.cdCommand(vm.place), execute = true) },
            )
        }
    }

    ask?.let { current ->
        when (current) {
            Ask.NewFolder -> NameDialog("Neuer Ordner", "", "Anlegen", { ask = null }) { vm.mkdir(it) }
            Ask.NewFile -> NameDialog("Neue Textdatei", "notizen.txt", "Anlegen", { ask = null }) { vm.newFile(it) }
            is Ask.Rename -> NameDialog("Umbenennen", current.item.name, "Umbenennen", { ask = null }) {
                vm.rename(current.item, it)
            }
            is Ask.Delete -> AlertDialog(
                onDismissRequest = { ask = null },
                title = {
                    Text(
                        if (current.items.size == 1) "„${current.items[0].name}“ löschen?"
                        else "${current.items.size} Einträge löschen?"
                    )
                },
                text = { Text("Ordner werden samt Inhalt gelöscht. Das lässt sich nicht rückgängig machen.") },
                confirmButton = {
                    TextButton(onClick = { ask = null; vm.delete(current.items) }) { Text("Löschen", color = Danger) }
                },
                dismissButton = { TextButton(onClick = { ask = null }) { Text("Abbrechen") } },
            )
        }
    }
}

@Composable
private fun HeaderButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(Surface1).border(1.dp, Hairline, CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = TextPrimary, modifier = Modifier.size(20.dp)) }
}

/** Menü „Erweitert“: alles, was man selten braucht. */
@Composable
private fun MoreMenu(vm: FilesViewModel, onNewFile: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        HeaderButton(Icons.Outlined.MoreVert, "Erweitert") { open = true }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Neue Textdatei") },
                onClick = { open = false; onNewFile() },
            )
            DropdownMenuItem(
                text = { Text(if (vm.showHidden) "Versteckte Dateien ausblenden" else "Versteckte Dateien zeigen") },
                onClick = { open = false; vm.toggleHidden() },
            )
            DropdownMenuItem(
                text = { Text("Ganzes Kali-System (/)") },
                onClick = { open = false; vm.switchTo(Place(Volume.Kali, "/")) },
            )
            DropdownMenuItem(
                text = { Text("Alles auswählen") },
                onClick = { open = false; vm.selectAll() },
            )
        }
    }
}

/** Speicherorte als Reiter: Kali-Home, Handy, Downloads. */
@Composable
private fun VolumeTabs(place: Place, onSelect: (Place) -> Unit) {
    val tabs = listOf(
        Triple("Kali", FilesViewModel.HOME, place.volume == Volume.Kali),
        Triple("Handy", FilesViewModel.PHONE, place.volume == Volume.Phone && !place.isInside(FilesViewModel.DOWNLOADS)),
        Triple("Downloads", FilesViewModel.DOWNLOADS, place.isInside(FilesViewModel.DOWNLOADS)),
    )
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        tabs.forEach { (label, target, active) ->
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (active) Ink else TextSecondary,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (active) Accent else Surface1)
                    .border(1.dp, if (active) Accent else Hairline, CircleShape)
                    .clickable { onSelect(target) }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }
}

/** Pfad zum Antippen, z. B. Kali › root › Berichte. */
@Composable
private fun Breadcrumbs(place: Place, onGo: (Place) -> Unit) {
    val chain = generateSequence(place) { it.parent }.toList().asReversed()
    val scroll = rememberScrollState()
    LaunchedEffect(place) { scroll.scrollTo(scroll.maxValue) }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        chain.forEachIndexed { i, p ->
            if (i > 0) Text(" › ", color = TextTertiary, style = MaterialTheme.typography.bodyMedium)
            val last = i == chain.lastIndex
            Text(
                if (p.isRoot) (if (p.volume == Volume.Kali) "Kali" else "Handy") else p.name,
                style = MaterialTheme.typography.bodyMedium,
                color = if (last) TextPrimary else TextSecondary,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(enabled = !last) { onGo(p) }
                    .padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntryRow(entry: Entry, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(shape)
            .background(if (selected) Accent.copy(alpha = 0.12f) else androidx.compose.ui.graphics.Color.Transparent)
            .border(1.dp, if (selected) Accent.copy(alpha = 0.4f) else androidx.compose.ui.graphics.Color.Transparent, shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 8.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = if (entry.isDir) Accent else TextSecondary
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                .background(if (entry.isDir) Accent.copy(alpha = 0.09f) else Surface2)
                .border(1.dp, if (entry.isDir) Accent.copy(alpha = 0.16f) else Hairline, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(iconFor(entry), null, tint = tint, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    entry.name, style = MaterialTheme.typography.bodyLarge,
                    color = if (entry.broken) TextTertiary else TextPrimary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                if (entry.isLink) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Outlined.Link, "Verknüpfung", tint = TextTertiary, modifier = Modifier.size(14.dp))
                }
            }
            Text(
                details(entry), style = MaterialTheme.typography.bodySmall, color = TextTertiary,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val dateFormat = SimpleDateFormat("d. MMM yyyy, HH:mm", Locale.GERMANY)

private fun details(entry: Entry): String = buildString {
    if (entry.isLink) append("→ ${entry.linkTarget ?: "?"}").also { if (entry.broken) append(" (fehlt)") }
    else {
        if (!entry.isDir) append(formatSize(entry.size)).append(" · ")
        append(dateFormat.format(Date(entry.modified)))
    }
}

fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(Locale.GERMANY, "%.1f KB", bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> String.format(Locale.GERMANY, "%.1f MB", bytes / 1024.0 / 1024)
    else -> String.format(Locale.GERMANY, "%.2f GB", bytes / 1024.0 / 1024 / 1024)
}

private fun iconFor(entry: Entry): ImageVector {
    if (entry.isDir) return KpIcons.Files
    val mime = FilesViewModel.mimeOf(entry.name) ?: ""
    val ext = entry.name.substringAfterLast('.', "").lowercase()
    return when {
        mime.startsWith("image/") -> Icons.Outlined.Image
        mime.startsWith("video/") -> Icons.Outlined.Movie
        mime.startsWith("audio/") -> Icons.Outlined.MusicNote
        ext == "apk" -> Icons.Outlined.Android
        ext in setOf("zip", "gz", "xz", "bz2", "tar", "tgz", "7z", "rar", "zst", "deb") -> Icons.Outlined.Archive
        ext in setOf("sh", "py", "rb", "pl", "js", "go", "c", "rs", "kt", "java") -> Icons.Outlined.Terminal
        else -> Icons.Outlined.Description
    }
}

@Composable
private fun EmptyHint(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
    }
}

@Composable
private fun PhoneAccess(onAllow: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Zugriff auf den Handy-Speicher", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Spacer(Modifier.height(8.dp))
        Text(
            "Damit Hexdeck Fotos, Downloads und andere Dateien zeigen kann. In Kali liegt der Speicher " +
                "dann unter /sdcard (gilt für neu geöffnete Terminals).",
            style = MaterialTheme.typography.bodyMedium, color = TextSecondary,
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onAllow) { Text("Zugriff erlauben") }
    }
}

@Composable
private fun BarShell(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Surface1)
            .border(1.dp, Hairline, RoundedCornerShape(20.dp))
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

@Composable
private fun BarAction(icon: ImageVector, label: String, color: androidx.compose.ui.graphics.Color = TextPrimary, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(3.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = color)
    }
}

/** Standard unten: den aktuellen Ordner im Terminal öffnen. */
@Composable
private fun FolderBar(enabled: Boolean, onTerminal: () -> Unit) {
    if (!enabled) return
    BarShell {
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable(onClick = onTerminal)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(KpIcons.Terminal, null, tint = Accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text("Ordner im Terminal öffnen", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
        }
    }
}

@Composable
private fun SelectionBar(
    count: Int,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onRename: (() -> Unit)?,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onOpenWith: (() -> Unit)?,
    onTerminal: (() -> Unit)?,
    onSelectAll: () -> Unit,
    onClear: () -> Unit,
) {
    var more by remember { mutableStateOf(false) }
    Column {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("$count ausgewählt", style = MaterialTheme.typography.labelLarge, color = TextSecondary, modifier = Modifier.weight(1f))
            Icon(
                Icons.Outlined.Close, "Auswahl aufheben", tint = TextSecondary,
                modifier = Modifier.size(28.dp).clip(CircleShape).clickable(onClick = onClear).padding(4.dp),
            )
        }
        BarShell {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceEvenly) {
                BarAction(Icons.Outlined.ContentCopy, "Kopieren", onClick = onCopy)
                BarAction(Icons.Outlined.ContentCut, "Verschieben", onClick = onMove)
                if (onRename != null) BarAction(Icons.Outlined.Edit, "Umbenennen", onClick = onRename)
                BarAction(Icons.Outlined.Delete, "Löschen", color = Danger, onClick = onDelete)
                Box {
                    BarAction(Icons.Outlined.MoreVert, "Mehr") { more = true }
                    DropdownMenu(more, onDismissRequest = { more = false }) {
                        DropdownMenuItem(text = { Text("Teilen") }, leadingIcon = { Icon(Icons.Outlined.Share, null) },
                            onClick = { more = false; onShare() })
                        onOpenWith?.let {
                            DropdownMenuItem(text = { Text("Öffnen mit …") }, leadingIcon = { Icon(KpIcons.ArrowUpRight, null) },
                                onClick = { more = false; it() })
                        }
                        onTerminal?.let {
                            DropdownMenuItem(text = { Text("Im Terminal öffnen") }, leadingIcon = { Icon(KpIcons.Terminal, null) },
                                onClick = { more = false; it() })
                        }
                        DropdownMenuItem(text = { Text("Alles auswählen") }, onClick = { more = false; onSelectAll() })
                    }
                }
            }
        }
    }
}

@Composable
private fun PasteBar(text: String, enabled: Boolean, onPaste: () -> Unit, onCancel: () -> Unit) {
    BarShell {
        Text(
            text, style = MaterialTheme.typography.bodyMedium, color = TextSecondary,
            modifier = Modifier.weight(1f).padding(start = 10.dp),
        )
        TextButton(onClick = onCancel) { Text("Abbrechen", color = TextSecondary) }
        Button(onClick = onPaste, enabled = enabled) { Text("Hier einfügen") }
    }
}

@Composable
private fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(name, { name = it.replace("/", "") }, singleLine = true, label = { Text("Name") })
        },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onOk(name) }, enabled = name.isNotBlank()) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}

/** Einfacher Texteditor für Konfigurationsdateien, Notizen und Skripte. */
@Composable
private fun TextEditor(doc: TextDoc, vm: FilesViewModel, onTerminal: () -> Unit) {
    var confirmClose by remember { mutableStateOf(false) }
    val close = { if (doc.changed) confirmClose = true else vm.closeDoc() }
    BackHandler { close() }
    Column(Modifier.fillMaxSize().background(Ink).windowInsetsPadding(WindowInsets.navigationBars).imePadding()) {
        ScreenHeader(doc.place.name, onBack = close) {
            HeaderButton(KpIcons.Terminal, "Im Terminal mit nano öffnen", onTerminal)
            Spacer(Modifier.width(8.dp))
            Button(onClick = vm::saveDoc, enabled = doc.changed && vm.busy == null) { Text("Speichern") }
        }
        Text(
            doc.place.kaliPath, style = MaterialTheme.typography.bodySmall, color = TextTertiary,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 18.dp),
        )
        Spacer(Modifier.height(8.dp))
        BasicTextField(
            value = doc.text,
            onValueChange = { doc.text = it },
            textStyle = MaterialTheme.typography.bodySmall.copy(
                fontFamily = FontFamily.Monospace, fontSize = 13.sp, color = TextPrimary, lineHeight = 19.sp,
            ),
            cursorBrush = SolidColor(Accent),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Surface1)
                .border(1.dp, Hairline, RoundedCornerShape(14.dp))
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
        )
        Spacer(Modifier.height(8.dp))
    }
    if (confirmClose) {
        AlertDialog(
            onDismissRequest = { confirmClose = false },
            title = { Text("Änderungen verwerfen?") },
            text = { Text("Die Datei wurde geändert, aber nicht gespeichert.") },
            confirmButton = { TextButton(onClick = { confirmClose = false; vm.closeDoc() }) { Text("Verwerfen", color = Danger) } },
            dismissButton = {
                TextButton(onClick = { confirmClose = false; vm.saveDoc(close = true) }) { Text("Speichern") }
            },
        )
    }
}
