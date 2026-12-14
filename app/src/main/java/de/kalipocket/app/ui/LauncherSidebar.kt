package de.kalipocket.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.kalipocket.app.AppViewModel
import de.kalipocket.app.Screen
import de.kalipocket.app.launcher.AndroidApp
import de.kalipocket.app.launcher.KaliFunction
import de.kalipocket.app.launcher.Pin
import de.kalipocket.app.launcher.SlotStore
import de.kalipocket.app.launcher.launchApp
import de.kalipocket.app.launcher.loadAndroidApp
import de.kalipocket.app.ui.icons.KpIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Seitenleiste im Stil des Ubuntu-Touch-Launchers: oben das Logo für die
 * App-Übersicht, darunter die angehefteten Kali-Funktionen und sieben
 * Schnellstart-Felder für Android-Apps, unten Task-Manager und Einstellungen.
 * Auf dem Startbildschirm immer sichtbar, sonst per Wisch vom linken Rand.
 */
@Composable
fun LauncherSidebar(vm: AppViewModel, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(modifier.fillMaxHeight()) {
        Column(
            Modifier.width(76.dp).fillMaxHeight().background(colors.surface.copy(alpha = 0.72f))
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top))
                // Sonst verschwindet der unterste Knopf hinter der Navigationsleiste.
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                .padding(top = 12.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SidebarButton(onClick = { vm.open(Screen.Apps) }, label = "Alle Apps", plain = true) {
                Icon(KpIcons.Mark, null, tint = colors.primary, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(7.dp))
            Box(Modifier.width(28.dp).height(1.dp).background(colors.outlineVariant))
            Spacer(Modifier.height(7.dp))
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                for (pin in vm.pins.pins) {
                    when (pin) {
                        is Pin.Kali -> SidebarButton(
                            onClick = { vm.open(pin.function) },
                            label = pin.function.label,
                            onUnpin = { vm.pins.unpin(pin) },
                        ) { Icon(pin.function.icon, null, tint = colors.onSurface, modifier = Modifier.size(24.dp)) }
                        is Pin.App -> PinnedApp(vm, pin)
                    }
                }
                Box(Modifier.width(28.dp).height(1.dp).background(colors.outlineVariant))
                for (index in 0 until SlotStore.COUNT) QuickSlot(vm, index)
            }
            Spacer(Modifier.height(7.dp))
            TasksButton(vm)
            Spacer(Modifier.height(7.dp))
            SidebarButton(onClick = { vm.open(Screen.Settings) }, label = "Einstellungen") {
                Icon(KpIcons.Settings, null, tint = colors.onSurface, modifier = Modifier.size(24.dp))
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(colors.outlineVariant))
    }
}

/** Task-Manager mit Zahl: offene Terminals, Desktop und Hintergrund-Prozesse. */
@Composable
private fun TasksButton(vm: AppViewModel) {
    val colors = MaterialTheme.colorScheme
    LaunchedEffect(Unit) { vm.tasks.watch(intervalMs = 4_000) }
    val count = vm.tasks.count
    Box {
        SidebarButton(
            onClick = { vm.open(Screen.Tasks) },
            label = if (count == 0) "Task-Manager" else "Task-Manager, $count offen",
        ) { Icon(KpIcons.Tasks, null, tint = colors.onSurface, modifier = Modifier.size(24.dp)) }
        if (count > 0) {
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp).size(18.dp)
                    .clip(CircleShape).background(colors.primary),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (count > 9) "9+" else "$count", fontSize = 10.sp, color = colors.onPrimary, lineHeight = 10.sp)
            }
        }
    }
}

/**
 * Schnellstart-Feld: leer öffnet es die App-Auswahl, belegt startet es die App,
 * langer Druck tauscht die App aus.
 */
@Composable
private fun QuickSlot(vm: AppViewModel, index: Int) {
    val context = LocalContext.current
    val component = vm.slots[index]
    val app by produceState<AndroidApp?>(null, component) {
        value = component?.let { withContext(Dispatchers.IO) { loadAndroidApp(context, it) } }
    }
    val current = app
    if (component == null || current == null) {
        SidebarButton(onClick = { vm.pickAppForSlot(index) }, label = "Feld ${index + 1}: App wählen", empty = true) {
            Text("+", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        SidebarButton(
            onClick = { vm.sidebarOpen = false; launchApp(context, current) },
            label = current.label,
            onLongPress = { vm.pickAppForSlot(index) },
        ) { AppIcon(current, 32.dp) }
    }
}

@Composable
private fun PinnedApp(vm: AppViewModel, pin: Pin.App) {
    val context = LocalContext.current
    val app by produceState<AndroidApp?>(null, pin) {
        value = withContext(Dispatchers.IO) { loadAndroidApp(context, pin.component) }
    }
    val current = app ?: return
    SidebarButton(
        onClick = { vm.sidebarOpen = false; launchApp(context, current) },
        label = current.label,
        onUnpin = { vm.pins.unpin(pin) },
    ) { AppIcon(current, 32.dp) }
}

/** 48-dp-Kachel (13 Kacheln passen so ohne Scrollen auf ein normales Handy) der Leiste. Schrumpft beim Drücken leicht. Langer Druck: lösen. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SidebarButton(
    onClick: () -> Unit,
    label: String,
    plain: Boolean = false,
    empty: Boolean = false,
    onUnpin: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    var menu by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Box {
        Box(
            Modifier.size(48.dp).scale(if (pressed) 0.92f else 1f).clip(shape)
                .then(
                    when {
                        plain -> Modifier
                        // Leeres Feld: nur ein feiner Rahmen, kein gefüllter Grund.
                        empty -> Modifier.border(1.dp, if (pressed) colors.primary else colors.outlineVariant, shape)
                        else -> Modifier.background(colors.surfaceVariant)
                            .border(1.dp, if (pressed) colors.primary else colors.outlineVariant, shape)
                    },
                )
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClickLabel = label,
                    onClick = onClick,
                    onLongClick = onLongPress ?: onUnpin?.let { { menu = true } },
                ),
            contentAlignment = Alignment.Center,
        ) { content() }
        if (onUnpin != null) {
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                Text(label, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                DropdownMenuItem(text = { Text("Von der Seitenleiste lösen") }, onClick = { menu = false; onUnpin() })
            }
        }
    }
}

private val KaliFunction.icon: ImageVector
    get() = when (this) {
        KaliFunction.Terminal -> KpIcons.Terminal
        KaliFunction.Desktop -> KpIcons.Desktop
        KaliFunction.Tools -> KpIcons.Guide
    }

/**
 * Legt die Seitenleiste über [content]: Ein Wisch vom linken Rand nach rechts
 * blendet sie ein, ein Tipp daneben wieder aus. Tipps am Rand gehen weiter an
 * den Inhalt, erst eine klare Bewegung nach rechts wird zur Randgeste.
 */
@Composable
fun EdgeSidebarHost(vm: AppViewModel, enabled: Boolean, content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().then(
            if (!enabled) Modifier
            else Modifier.pointerInput(Unit) {
                val edge = 20.dp.toPx()
                val trigger = 32.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (down.position.x > edge) return@awaitEachGesture
                    var dx = 0f
                    var dy = 0f
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        dx += change.position.x - change.previousPosition.x
                        dy += change.position.y - change.previousPosition.y
                        if (dx > trigger && dx > abs(dy) * 1.5f) {
                            vm.sidebarOpen = true
                            // Rest der Geste gehört der Leiste, nicht dem Inhalt darunter.
                            while (true) {
                                val rest = awaitPointerEvent(PointerEventPass.Initial)
                                rest.changes.forEach { it.consume() }
                                if (rest.changes.none { it.pressed }) break
                            }
                            break
                        }
                        if (abs(dy) > trigger || dx < -edge) break
                    }
                }
            },
        ),
    ) {
        content()
        AnimatedVisibility(enabled && vm.sidebarOpen, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        vm.sidebarOpen = false
                    },
            )
        }
        AnimatedVisibility(
            enabled && vm.sidebarOpen,
            enter = slideInHorizontally { -it },
            exit = slideOutHorizontally { -it },
        ) {
            LauncherSidebar(vm, Modifier.background(MaterialTheme.colorScheme.background).safeDrawingPadding())
        }
    }
}
