package de.kalipocket.app.ui

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.kalipocket.app.AppViewModel
import de.kalipocket.app.Screen
import de.kalipocket.app.desktop.TerminalApp
import de.kalipocket.app.tools.ToolCategory
import de.kalipocket.app.ui.icons.KpIcons
import de.kalipocket.app.ui.theme.Accent
import de.kalipocket.app.ui.theme.AccentDeep
import de.kalipocket.app.ui.theme.Hairline
import de.kalipocket.app.ui.theme.Ink
import de.kalipocket.app.ui.theme.Success
import de.kalipocket.app.ui.theme.Surface1
import de.kalipocket.app.ui.theme.Surface2
import de.kalipocket.app.ui.theme.TextPrimary
import de.kalipocket.app.ui.theme.TextSecondary
import de.kalipocket.app.ui.theme.TextTertiary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class Tile(
    val label: String,
    val hint: String,
    val icon: ImageVector,
    /** Funktion kommt noch, die Kachel zeigt „Bald“. */
    val soon: Boolean = false,
    val onClick: (() -> Unit)?,
)

/**
 * Startbildschirm im eigenen KaliPocket-Aufbau (angelehnt an Ubuntu Touch):
 * links eine feste Leiste mit den Haupt-Apps, oben rechts Indikatoren,
 * in der Mitte wischbare Bereiche. „Start“ zeigt das Standardvorgehen,
 * „Weitere“ alles Übrige. Hochwischen öffnet alle Apps.
 *
 * Die optionalen Parameter sind Steckplätze für Teile, die in eigenen Dateien
 * entstehen (App-Liste, Tresor, Statusleiste, Sicherheitsknopf, Seitenleiste
 * mit angehefteten Apps). Ohne [sidebar] zeigt Home eine eigene feste Leiste.
 */
@Composable
fun HomeScreen(
    vm: AppViewModel,
    onOpenApps: (() -> Unit)? = null,
    onOpenVault: (() -> Unit)? = null,
    statusBar: (@Composable () -> Unit)? = null,
    safetyButton: (@Composable () -> Unit)? = null,
    sidebar: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val soon = { name: String ->
        Toast.makeText(context, "$name kommt mit einem der nächsten Updates.", Toast.LENGTH_SHORT).show()
    }
    val openCodeReady = remember { TerminalApp.OpenCode.isInstalled(vm.env.rootfs) }

    val terminal = Tile("Terminal", "Kali-Shell öffnen", KpIcons.Terminal) { vm.open(Screen.Terminal) }
    val main = listOf(
        Tile("Browser", "Im Netz surfen", KpIcons.Browser) { vm.open(Screen.Browser) },
        Tile("Dateien", "Kali und Handy", KpIcons.Files) { vm.open(Screen.Files) },
        Tile(
            "OpenCode", if (openCodeReady) "KI fürs Programmieren" else "Einrichten",
            KpIcons.Code,
        ) {
            if (openCodeReady) vm.runInTerminal(TerminalApp.OpenCode.program, execute = true)
            else vm.open(Screen.Desktop)
        },
        Tile("Server & SSH", "Per SSH verbinden", KpIcons.Server) { vm.open(Screen.Servers) },
        // Die fünfte Kachel steht allein in der letzten Reihe und ist darum breit.
        Tile("Desktop", "Kali mit Fenstern und Startmenü, wie am PC", KpIcons.Desktop) { vm.open(Screen.Desktop) },
    ).map { if (it.onClick == null) it.copy(soon = true, onClick = { soon(it.label) }) else it }
    val more = buildList {
        add(Tile("Tool-Hilfe", "Werkzeuge mit Beispielen", KpIcons.Guide) { vm.openTools(null) })
        add(Tile("Pakete", "Tools nachinstallieren", KpIcons.Package) { vm.open(Screen.Packages) })
        onOpenVault?.let { add(Tile("Tresor", "Geschützter Ordner", KpIcons.Shield, onClick = it)) }
        add(Tile("Einstellungen", "Akku, Hintergrund, Kali", KpIcons.Settings) { vm.open(Screen.Settings) })
    }
    val rail = listOf(terminal) + main
    val railBottom = buildList {
        onOpenApps?.let { add(Tile("Alle Apps", "", KpIcons.Apps, onClick = it)) }
        add(Tile("Einstellungen", "", KpIcons.Settings) { vm.open(Screen.Settings) })
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Ink)
            .drawBehind { backdrop() },
    ) {
        Row(Modifier.fillMaxSize()) {
            if (sidebar != null) sidebar() else LauncherRail(rail, railBottom)
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(onOpenApps) {
                        if (onOpenApps == null) return@pointerInput
                        var dragged = 0f
                        detectVerticalDragGestures(
                            onDragStart = { dragged = 0f },
                            onDragEnd = { if (dragged < -120f) onOpenApps() },
                        ) { _, dy -> dragged += dy }
                    }
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top))
                    .padding(top = 14.dp, bottom = 12.dp),
            ) {
                val pager = rememberPagerState { 2 }
                // Auf „Start“ steht die Uhr schon groß, oben nur auf den anderen Bereichen.
                Indicators(vm.kaliInstalled, showTime = pager.currentPage != 0, safetyButton)
                statusBar?.let {
                    Box(Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) { it() }
                }
                ScopeTabs(listOf("Start", "Weitere"), pager)
                HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page ->
                    when (page) {
                        0 -> StartScope(terminal, main, vm.kaliInstalled)
                        else -> MoreScope(more)
                    }
                }
                if (onOpenApps != null) AllAppsHandle(onOpenApps)
            }
        }
    }
}

/** Feste Leiste links wie ein Programmstarter: Haupt-Apps oben, System unten. */
@Composable
private fun LauncherRail(top: List<Tile>, bottom: List<Tile>) {
    Column(
        Modifier
            .fillMaxHeight()
            .width(76.dp)
            .background(Surface1.copy(alpha = 0.72f))
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top))
            .drawBehind {
                drawLine(Hairline, Offset(size.width, 0f), Offset(size.width, size.height), 1.dp.toPx())
            }
            .padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
            Icon(KpIcons.Mark, "KaLux", tint = Accent, modifier = Modifier.size(28.dp))
        }
        Box(Modifier.width(28.dp).height(1.dp).background(Hairline))
        top.forEach { RailItem(it) }
        Spacer(Modifier.weight(1f))
        bottom.forEach { RailItem(it) }
    }
}

@Composable
private fun RailItem(tile: Tile) {
    val shape = RoundedCornerShape(16.dp)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.92f else 1f, tween(110), label = "rail")
    Box(
        Modifier
            .scale(scale)
            .size(52.dp)
            .clip(shape)
            .background(if (pressed) Accent.copy(alpha = 0.14f) else Surface2)
            .border(1.dp, if (pressed) Accent.copy(alpha = 0.4f) else Hairline, shape)
            .clickable(interactionSource = source, indication = null, onClick = tile.onClick!!),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            tile.icon, tile.label,
            tint = if (tile.soon) TextTertiary else TextPrimary,
            modifier = Modifier.size(24.dp),
        )
    }
}

/** Indikatoren oben rechts: Kali-Status, Uhrzeit, Sicherheitsknopf. */
@Composable
private fun Indicators(installed: Boolean, showTime: Boolean, safetyButton: (@Composable () -> Unit)?) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(10_000) } }
    Row(
        Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("KaLux", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
        Spacer(Modifier.weight(1f))
        ReadyChip(installed)
        if (showTime) {
            Spacer(Modifier.width(12.dp))
            Text(
                SimpleDateFormat("HH:mm", Locale.GERMANY).format(now),
                style = MaterialTheme.typography.labelLarge, color = TextPrimary,
            )
        }
        safetyButton?.let {
            Spacer(Modifier.width(10.dp))
            it()
        }
    }
}

/** Bereichs-Titel zum Antippen, der aktive groß und hell. */
@Composable
private fun ScopeTabs(titles: List<String>, pager: PagerState) {
    val scope = rememberCoroutineScope()
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 4.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        titles.forEachIndexed { i, title ->
            val active = pager.currentPage == i
            Column(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { scope.launch { pager.animateScrollToPage(i) } }
                    .padding(horizontal = 2.dp, vertical = 4.dp),
            ) {
                Text(
                    title,
                    style = if (active) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
                    color = if (active) TextPrimary else TextTertiary,
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier.width(if (active) 22.dp else 0.dp).height(3.dp).clip(CircleShape).background(Accent),
                )
            }
        }
    }
}

/** Bereich „Start“: Begrüßung, Terminal groß, die Haupt-Apps als Kacheln. */
@Composable
private fun StartScope(terminal: Tile, main: List<Tile>, installed: Boolean) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Greeting()
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(16.dp))
        HeroTile(terminal, installed)
        Spacer(Modifier.height(12.dp))
        main.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { MainTile(it, Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** Bereich „Weitere“: alles, was man seltener braucht, als ruhige Liste. */
@Composable
private fun MoreScope(more: List<Tile>) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 18.dp).padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        more.forEach { tile ->
            Pressable(onClick = tile.onClick!!, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconChip(tile.icon, 40)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tile.label, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(tile.hint, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Icon(KpIcons.ArrowUpRight, null, tint = TextTertiary, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun Greeting() {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { now = Date(); delay(10_000) } }
    val hour = SimpleDateFormat("H", Locale.GERMANY).format(now).toInt()
    val hello = when (hour) {
        in 5..10 -> "Guten Morgen"
        in 11..17 -> "Guten Tag"
        in 18..22 -> "Guten Abend"
        else -> "Gute Nacht"
    }
    Column(Modifier.fillMaxWidth().padding(top = 22.dp)) {
        Text(
            SimpleDateFormat("HH:mm", Locale.GERMANY).format(now),
            style = MaterialTheme.typography.displayLarge, color = TextPrimary,
        )
        Text(
            "$hello · " + SimpleDateFormat("EEEE, d. MMMM", Locale.GERMANY).format(now),
            style = MaterialTheme.typography.bodyLarge, color = TextSecondary,
        )
    }
}

/** Dunkler Grund mit zwei weichen Lichtflecken und einem kaum sichtbaren Punkteraster. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.backdrop() {
    val w = size.width
    val h = size.height
    drawRect(
        Brush.radialGradient(
            listOf(AccentDeep.copy(alpha = 0.22f), Color.Transparent),
            center = Offset(w * 0.15f, h * 0.02f), radius = w * 1.1f,
        )
    )
    drawRect(
        Brush.radialGradient(
            listOf(Color(0xFF1FA67A).copy(alpha = 0.08f), Color.Transparent),
            center = Offset(w * 1.0f, h * 0.95f), radius = w * 0.9f,
        )
    )
    val step = 22.dp.toPx()
    val dot = Color.White.copy(alpha = 0.035f)
    var y = step / 2
    while (y < h) {
        var x = step / 2
        while (x < w) { drawCircle(dot, radius = 0.9.dp.toPx(), center = Offset(x, y)); x += step }
        y += step
    }
}

@Composable
private fun ReadyChip(installed: Boolean) {
    val color = if (installed) Success else TextTertiary
    Row(
        Modifier
            .clip(CircleShape)
            .border(1.dp, Hairline, CircleShape)
            .background(Surface1.copy(alpha = 0.7f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(
            if (installed) "Kali bereit" else "Nicht installiert",
            style = MaterialTheme.typography.labelMedium, color = TextSecondary,
        )
    }
}

/** Kachel, die beim Drücken leicht einsinkt. */
@Composable
private fun Pressable(
    onClick: () -> Unit,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    background: Brush = Brush.linearGradient(listOf(Surface1, Surface1)),
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, tween(120), label = "press")
    Box(
        modifier
            .scale(scale)
            .clip(shape)
            .background(background)
            .border(BorderStroke(1.dp, if (pressed) Accent.copy(alpha = 0.5f) else Hairline), shape)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
    ) { content() }
}

@Composable
private fun IconChip(icon: ImageVector, size: Int = 44, tint: Color = Accent) {
    Box(
        Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size * 0.32f).dp))
            .background(Accent.copy(alpha = 0.09f))
            .border(1.dp, Accent.copy(alpha = 0.16f), RoundedCornerShape((size * 0.32f).dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size((size * 0.52f).dp))
    }
}

/** Große Terminal-Kachel mit angedeuteter Eingabezeile. */
@Composable
private fun HeroTile(tile: Tile, installed: Boolean) {
    var cursor by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { while (true) { delay(550); cursor = !cursor } }
    Pressable(
        onClick = tile.onClick!!,
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth(),
        background = Brush.linearGradient(
            listOf(Color(0xFF12243A), Surface1),
            start = Offset.Zero, end = Offset(900f, 500f),
        ),
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconChip(tile.icon, 48)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(tile.label, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Text(tile.hint, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
                Icon(KpIcons.ArrowUpRight, null, tint = TextTertiary, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(18.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Ink.copy(alpha = 0.55f))
                    .border(1.dp, Hairline, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                val mono = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                Text(
                    if (installed) "┌──(root@pocket)-[~]" else "Kali ist noch nicht installiert",
                    style = mono, color = TextTertiary,
                )
                Row {
                    Text("└─", style = mono, color = TextTertiary)
                    Text("$ ", style = mono, color = Accent, fontWeight = FontWeight.SemiBold)
                    Text(if (cursor) "▍" else " ", style = mono, color = Accent)
                }
            }
        }
    }
}

@Composable
private fun MainTile(tile: Tile, modifier: Modifier = Modifier) {
    val soon = tile.soon
    Pressable(onClick = tile.onClick!!, shape = RoundedCornerShape(22.dp), modifier = modifier.height(116.dp)) {
        Box(Modifier.fillMaxSize().padding(16.dp)) {
            IconChip(tile.icon, 42, tint = if (soon) TextSecondary else Accent)
            if (soon) {
                Text(
                    "BALD",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(CircleShape)
                        .border(1.dp, Hairline, CircleShape)
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
            Column(Modifier.align(Alignment.BottomStart)) {
                Text(tile.label, style = MaterialTheme.typography.titleMedium, color = TextPrimary, maxLines = 1)
                Text(tile.hint, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1)
            }
        }
    }
}

@Composable
private fun AllAppsHandle(onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.width(36.dp).height(4.dp).clip(CircleShape).background(Surface2.copy(alpha = 1f)).border(1.dp, Hairline, CircleShape))
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(KpIcons.Apps, null, tint = TextSecondary, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text("Alle Apps", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        }
    }
}
