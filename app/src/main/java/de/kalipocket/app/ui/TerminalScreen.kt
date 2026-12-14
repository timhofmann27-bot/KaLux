package de.kalipocket.app.ui

import android.graphics.Typeface
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.termux.view.TerminalView
import de.kalipocket.app.AppViewModel
import de.kalipocket.app.terminal.TerminalInput
import de.kalipocket.app.terminal.TerminalTab
import de.kalipocket.app.ui.theme.KaliBlue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val TerminalBackground = Color(0xFF0A0A0A)
internal val BarBackground = Color(0xFF16181D)
private val KeyBackground = Color(0xFF262A32)

/** Vollwertiges Terminal mit Tabs, Farben und Zusatztasten. */
@Composable
fun TerminalScreen(vm: AppViewModel) {
    val terminals = vm.terminals
    val context = LocalContext.current
    val input = remember {
        TerminalInput(context) { session ->
            terminals.tabs.firstOrNull { it.session === session }?.let(terminals::close)
        }
    }
    fun leave() { input.hideKeyboard(); vm.back() }

    LaunchedEffect(Unit) { if (terminals.tabs.isEmpty()) terminals.openTab() }

    val current = terminals.current
    Column(Modifier.fillMaxSize().background(TerminalBackground).imePadding()) {
        TabBar(
            tabs = terminals.tabs,
            current = current,
            onBack = ::leave,
            onSelect = terminals::select,
            onClose = { tab ->
                terminals.close(tab)
                if (terminals.tabs.isEmpty()) leave()
            },
            onNew = terminals::openTab,
        )
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 4.dp)) {
            if (current != null) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        TerminalView(ctx, null).apply {
                            isFocusable = true
                            isFocusableInTouchMode = true
                            keepScreenOn = true
                            setTerminalViewClient(input)
                            setTextSize(input.fontSizePx())
                            setTypeface(Typeface.MONOSPACE)
                            input.view = this
                            terminals.attach(this)
                        }
                    },
                    update = { view ->
                        if (view.currentSession !== current.session) {
                            view.stopTextSelectionMode()
                            view.attachSession(current.session)
                            view.onScreenUpdated()
                        }
                        view.requestFocus()
                    },
                    onRelease = { view ->
                        terminals.detach(view)
                        if (input.view === view) input.view = null
                    },
                )
            }
        }
        ExtraKeys(input, onPaste = { current?.let { terminals.paste(it.session) } })
    }
}

@Composable
private fun TabBar(
    tabs: List<TerminalTab>,
    current: TerminalTab?,
    onBack: () -> Unit,
    onSelect: (TerminalTab) -> Unit,
    onClose: (TerminalTab) -> Unit,
    onNew: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().background(BarBackground).windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top)).padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück", tint = Color.White) }
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            tabs.forEach { tab ->
                val selected = tab === current
                Row(
                    Modifier.clip(RoundedCornerShape(10.dp))
                        .background(if (selected) KaliBlue else KeyBackground)
                        .clickable { onSelect(tab) }
                        .padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (tab.finished) "Kali ${tab.number} (beendet)" else "Kali ${tab.number}",
                        color = Color.White, fontSize = 13.sp, maxLines = 1,
                    )
                    IconButton(onClick = { onClose(tab) }, modifier = Modifier.size(36.dp)) {
                        Icon(
                            Icons.Filled.Close, "Kali ${tab.number} schließen",
                            tint = Color.White, modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
        IconButton(onClick = onNew) { Icon(Icons.Filled.Add, "Neuer Tab", tint = Color.White) }
    }
}

/** Tasten, die auf Handy-Tastaturen fehlen. */
@Composable
private fun ExtraKeys(input: TerminalInput, onPaste: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(BarBackground).padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val key = Modifier.weight(1f)
            Key("ESC", key) { input.sendKey(KeyEvent.KEYCODE_ESCAPE) }
            Key("/", key) { input.sendText("/") }
            Key("-", key) { input.sendText("-") }
            Key("|", key) { input.sendText("|") }
            Key("POS1", key) { input.sendKey(KeyEvent.KEYCODE_MOVE_HOME) }
            Key("↑", key, repeat = true) { input.sendKey(KeyEvent.KEYCODE_DPAD_UP) }
            Key("ENDE", key) { input.sendKey(KeyEvent.KEYCODE_MOVE_END) }
            Key("BILD↑", key, repeat = true) { input.sendKey(KeyEvent.KEYCODE_PAGE_UP) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val key = Modifier.weight(1f)
            Key("TAB", key) { input.sendKey(KeyEvent.KEYCODE_TAB) }
            Key("STRG", key, active = input.ctrl) { input.ctrl = !input.ctrl }
            Key("ALT", key, active = input.alt) { input.alt = !input.alt }
            Box(
                key.height(40.dp).clip(RoundedCornerShape(8.dp)).background(KeyBackground).clickable(onClick = onPaste),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.ContentPaste, "Einfügen", tint = Color.White, modifier = Modifier.size(18.dp)) }
            Key("←", key, repeat = true) { input.sendKey(KeyEvent.KEYCODE_DPAD_LEFT) }
            Key("↓", key, repeat = true) { input.sendKey(KeyEvent.KEYCODE_DPAD_DOWN) }
            Key("→", key, repeat = true) { input.sendKey(KeyEvent.KEYCODE_DPAD_RIGHT) }
            Key("BILD↓", key, repeat = true) { input.sendKey(KeyEvent.KEYCODE_PAGE_DOWN) }
        }
    }
}

/** Eine Zusatztaste. Mit [repeat] wiederholt sie sich beim Gedrückthalten. */
@Composable
internal fun Key(
    label: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    repeat: Boolean = false,
    onPress: () -> Unit,
) {
    val press by rememberUpdatedState(onPress)
    val scope = rememberCoroutineScope()
    var down by remember { mutableStateOf(false) }
    Box(
        modifier
            .height(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active || down) KaliBlue else KeyBackground)
            .semantics { role = Role.Button; onClick { press(); true } }
            .pointerInput(repeat) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    down = true
                    press()
                    val repeater = if (repeat) scope.launch {
                        delay(400)
                        while (true) { press(); delay(60) }
                    } else null
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        repeater?.cancel()
                        down = false
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, color = Color.White, maxLines = 1, softWrap = false,
            fontFamily = FontFamily.Monospace, fontSize = if (label.length > 3) 10.sp else 13.sp,
        )
    }
}
