package de.kalipocket.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import de.kalipocket.app.AppViewModel
import de.kalipocket.app.ui.components.ScreenHeader
import de.kalipocket.app.launcher.AndroidApp
import de.kalipocket.app.launcher.AppIcons
import de.kalipocket.app.launcher.filterApps
import de.kalipocket.app.launcher.launchApp
import de.kalipocket.app.launcher.loadAndroidApps
import de.kalipocket.app.launcher.openAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * App-Übersicht im Stil von Ubuntu Touch: große Überschrift, Suchpille,
 * Raster aus runden Icons. Eintippen filtert, Enter startet den ersten Treffer.
 * Langer Druck: in ein Schnellstart-Feld legen oder App-Info öffnen.
 * Mit [AppViewModel.pickingSlot] dient sie zur Auswahl der App für ein Feld.
 */
@Composable
fun AppDrawerScreen(vm: AppViewModel) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<AndroidApp>?>(null) }
    var query by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    // Neu laden, wenn man zurückkommt: Es könnten Apps dazugekommen oder weg sein.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { reload++ }
    LaunchedEffect(reload) {
        val loaded = withContext(Dispatchers.IO) { loadAndroidApps(context) }
        apps = loaded
        val installed = loaded.map { it.component }.toSet()
        vm.pins.dropMissing(installed)
        vm.slots.dropMissing(installed)
    }

    val shown = remember(apps, query) { filterApps(apps.orEmpty(), query) }
    val gridState = rememberLazyGridState()
    LaunchedEffect(query) { gridState.scrollToItem(0) }

    val picking = vm.pickingSlot

    fun start(app: AndroidApp) {
        keyboard?.hide()
        if (picking != null) {
            // Auswahl für ein Schnellstart-Feld: belegen statt starten.
            vm.slots.set(picking, app.component)
            query = ""
            vm.back()
        } else if (launchApp(context, app)) {
            query = ""
            vm.back()
        }
    }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding().imePadding().padding(horizontal = 20.dp),
    ) {
        if (picking == null) {
            ScreenHeader("Apps", vm::back, horizontalPadding = 0.dp)
        } else {
            ScreenHeader("Feld ${picking + 1} belegen", vm::back, horizontalPadding = 0.dp) {
                if (vm.slots[picking] != null) {
                    TextButton(onClick = { vm.slots.set(picking, null); vm.back() }) { Text("Feld leeren") }
                }
            }
        }
        SearchPill(
            query, { query = it },
            onGo = { shown.firstOrNull()?.let(::start) },
            modifier = Modifier.padding(vertical = 16.dp).focusRequester(focus),
        )
        when {
            apps == null -> Unit
            shown.isEmpty() -> Text(
                "Keine App gefunden.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(shown, key = { it.component.flattenToString() }) { app ->
                    val inSlot = vm.slots.slots.indexOf(app.component).takeIf { it >= 0 }
                    AppCell(
                        app,
                        slotAction = when {
                            picking != null -> null
                            inSlot != null -> "Aus Schnellstart entfernen" to { vm.slots.set(inSlot, null) }
                            else -> vm.slots.firstEmpty()?.let { free ->
                                "In Schnellstart legen" to { vm.slots.set(free, app.component) }
                            }
                        },
                        onOpen = { start(app) },
                        onInfo = { openAppInfo(context, app) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchPill(query: String, onChange: (String) -> Unit, onGo: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp))
            .background(colors.surface)
            .border(1.dp, colors.outlineVariant, RoundedCornerShape(24.dp))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Search, null, tint = colors.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) Text("Apps durchsuchen", color = colors.onSurfaceVariant)
            BasicTextField(
                value = query,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = colors.onSurface, fontSize = 16.sp),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onGo() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppCell(
    app: AndroidApp,
    /** Menüeintrag für die Schnellstart-Felder (Text und Aktion), null blendet ihn aus. */
    slotAction: Pair<String, () -> Unit>?,
    onOpen: () -> Unit,
    onInfo: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .combinedClickable(onClick = onOpen, onLongClick = { menu = true })
                .padding(vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppIcon(app, 56.dp)
            Spacer(Modifier.height(6.dp))
            Text(
                app.label,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            slotAction?.let { (label, action) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; action() })
            }
            DropdownMenuItem(text = { Text("App-Info") }, onClick = { menu = false; onInfo() })
        }
    }
}

/** App-Icon auf einer runden Kachel. Lädt im Hintergrund und merkt es sich. */
@Composable
fun AppIcon(app: AndroidApp, size: Dp) {
    val context = LocalContext.current
    val icon by produceState(AppIcons.cached(app)?.asImageBitmap(), app) {
        if (value == null) value = withContext(Dispatchers.IO) { AppIcons.load(context, app) }?.asImageBitmap()
    }
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
    ) {
        icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(size * 0.86f)) }
    }
}

/**
 * Hochwischen auf [content] ruft [onOpen] auf. Scrollbare Bereiche darin
 * behalten ihre Gesten, weil sie die Bewegung zuerst bekommen.
 */
@Composable
fun SwipeUpToApps(onOpen: () -> Unit, content: @Composable () -> Unit) {
    val threshold = with(LocalDensity.current) { 80.dp.toPx() }
    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            var total = 0f
            detectVerticalDragGestures(
                onDragStart = { total = 0f },
                onDragEnd = { if (total < -threshold) onOpen() },
            ) { _, dy -> total += dy }
        },
    ) { content() }
}
