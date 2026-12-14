package de.kalipocket.app.ui

import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebChromeClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewmodel.compose.viewModel
import de.kalipocket.app.AppViewModel
import de.kalipocket.app.browser.AddressInput
import de.kalipocket.app.browser.BrowserTab
import de.kalipocket.app.browser.BrowserViewModel
import de.kalipocket.app.browser.LocalServices
import de.kalipocket.app.browser.SearchEngine
import de.kalipocket.app.ui.icons.KpIcons
import de.kalipocket.app.ui.theme.Accent
import de.kalipocket.app.ui.theme.Hairline
import de.kalipocket.app.ui.theme.Ink
import de.kalipocket.app.ui.theme.Surface1
import de.kalipocket.app.ui.theme.Surface2
import de.kalipocket.app.ui.theme.TextPrimary
import de.kalipocket.app.ui.theme.TextSecondary
import de.kalipocket.app.ui.theme.TextTertiary
import de.kalipocket.app.ui.theme.Warning
import kotlinx.coroutines.launch

private enum class BrowserSheet { Tabs, Library, Settings }

/**
 * Eingebauter Browser auf WebView-Basis. Vorne nur Adresszeile, Tabs und Menü;
 * Suchmaschine und Datenschutz-Schalter stehen in den Einstellungen unter „Erweitert“.
 */
@Composable
fun BrowserScreen(vm: AppViewModel) {
    val browser: BrowserViewModel = viewModel()
    val context = LocalContext.current
    DisposableEffect(context) {
        browser.attach(context)
        browser.active?.webView?.onResume()
        onDispose { browser.tabs.forEach { it.webView.onPause() } }
    }
    val tab = browser.active
    var sheet by remember { mutableStateOf<BrowserSheet?>(null) }

    BackHandler(enabled = tab?.canGoBack == true) { tab?.webView?.goBack() }
    BackHandler(enabled = tab != null && !tab.canGoBack && !tab.onStartPage) { tab?.let { browser.goStartPage(it) } }

    FileChooser(browser)

    Column(Modifier.fillMaxSize().background(Ink).imePadding()) {
        if (tab != null) {
            Toolbar(vm, browser, tab, onSheet = { sheet = it })
            Box(Modifier.fillMaxWidth().height(2.dp)) {
                if (tab.loading) {
                    LinearProgressIndicator(
                        progress = { tab.progress.coerceAtLeast(5) / 100f },
                        modifier = Modifier.fillMaxSize(),
                        color = Accent,
                        trackColor = Ink,
                        drawStopIndicator = {},
                    )
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (tab.onStartPage) {
                    StartPage(browser)
                } else {
                    key(tab.id) {
                        AndroidView(
                            factory = { tab.webView.also { (it.parent as? ViewGroup)?.removeView(it) } },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
    }

    when (sheet) {
        BrowserSheet.Tabs -> TabsSheet(browser) { sheet = null }
        BrowserSheet.Library -> LibrarySheet(browser) { sheet = null }
        BrowserSheet.Settings -> SettingsSheet(browser) { sheet = null }
        null -> {}
    }
    Prompts(browser)
}

@Composable
private fun Toolbar(vm: AppViewModel, browser: BrowserViewModel, tab: BrowserTab, onSheet: (BrowserSheet) -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top))
            .padding(start = 10.dp, end = 6.dp, top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        RoundButton(KpIcons.Back, "Zum Startbildschirm") { vm.back() }
        AddressBar(browser, tab, Modifier.weight(1f))
        if (tab.loading) {
            IconButtonPlain(Icons.Outlined.Close, "Stopp") { tab.webView.stopLoading() }
        } else if (!tab.onStartPage) {
            IconButtonPlain(Icons.Outlined.Refresh, "Neu laden") { tab.webView.reload() }
        }
        TabCount(browser.tabs.size) { onSheet(BrowserSheet.Tabs) }
        Box {
            IconButtonPlain(Icons.Outlined.MoreVert, "Menü") { menu = true }
            DropdownMenu(menu, { menu = false }, containerColor = Surface2) {
                val item = @Composable { label: String, action: () -> Unit ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; action() })
                }
                if (tab.canGoForward) item("Vorwärts") { tab.webView.goForward() }
                item("Neuer Tab") { browser.newTab() }
                if (!tab.onStartPage) {
                    item(if (browser.store.isBookmarked(tab.url)) "Lesezeichen entfernen" else "Lesezeichen setzen") {
                        browser.store.toggleBookmark(tab.title, tab.url)
                    }
                }
                item("Lesezeichen und Verlauf") { onSheet(BrowserSheet.Library) }
                if (!tab.onStartPage) {
                    item("Adresse kopieren") { clipboard.setText(AnnotatedString(tab.url)) }
                    item("In anderer App öffnen") {
                        runCatching {
                            context.startActivity(
                                Intent.createChooser(Intent(Intent.ACTION_VIEW, Uri.parse(tab.url)), "Öffnen mit"),
                            )
                        }
                    }
                }
                item("Einstellungen") { onSheet(BrowserSheet.Settings) }
            }
        }
    }
}

@Composable
private fun AddressBar(browser: BrowserViewModel, tab: BrowserTab, modifier: Modifier) {
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    var field by remember { mutableStateOf(TextFieldValue("")) }
    val shown = if (focused) field else TextFieldValue(AddressInput.display(tab.url))
    val shape = RoundedCornerShape(14.dp)
    BasicTextField(
        value = shown,
        onValueChange = { if (focused) field = it },
        singleLine = true,
        textStyle = TextStyle(color = TextPrimary, fontSize = 15.sp),
        cursorBrush = SolidColor(Accent),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onGo = {
            browser.go(field.text)
            focus.clearFocus()
        }),
        modifier = modifier
            .height(42.dp)
            .clip(shape)
            .background(Surface2)
            .border(1.dp, if (focused) Accent.copy(alpha = 0.6f) else Hairline, shape)
            .onFocusChanged {
                if (it.isFocused && !focused) field = TextFieldValue(tab.url, TextRange(0, tab.url.length))
                focused = it.isFocused
            },
        decorationBox = { inner ->
            Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                val (icon, tint) = when {
                    focused || tab.onStartPage -> Icons.Outlined.Search to TextTertiary
                    tab.url.startsWith("https://") -> Icons.Outlined.Lock to TextTertiary
                    AddressInput.isLocal(AddressInput.host(tab.url)) -> Icons.Outlined.LockOpen to TextTertiary
                    else -> Icons.Outlined.LockOpen to Warning
                }
                Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (shown.text.isEmpty()) {
                        Text("Suchen oder Adresse eingeben", color = TextTertiary, fontSize = 15.sp, maxLines = 1)
                    }
                    inner()
                }
                if (focused && field.text.isNotEmpty()) {
                    Icon(
                        Icons.Outlined.Close, "Leeren", tint = TextSecondary,
                        modifier = Modifier.size(18.dp).clickable { field = TextFieldValue("") },
                    )
                }
            }
        },
    )
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Surface1)
            .border(1.dp, Hairline, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = TextPrimary, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun IconButtonPlain(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(38.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = TextSecondary, modifier = Modifier.size(21.dp))
    }
}

@Composable
private fun TabCount(count: Int, onClick: () -> Unit) {
    Box(Modifier.size(38.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(22.dp).border(1.6.dp, TextSecondary, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (count > 99) "∞" else "$count", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** Startseite eines neuen Tabs: Lesezeichen, lokale Dienste, zuletzt besucht. */
@Composable
private fun StartPage(browser: BrowserViewModel) {
    val store = browser.store
    val status = browser.status
    val scope = rememberCoroutineScope()
    val services = status.ports?.let { LocalServices.from(it.ports) }
    val open = { url: String -> browser.active?.let { browser.load(it, url) } }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (store.bookmarks.isNotEmpty()) {
            item { SectionTitle("Lesezeichen") }
            items(store.bookmarks, key = { "b" + it.url }) { b ->
                LinkRow(b.title, AddressInput.display(b.url)) { open(b.url) }
            }
        }

        item { SectionTitle("Dienste auf diesem Handy") }
        when {
            status.scanning -> item { Hint("Suche läuft …") }
            services == null -> item {
                Hint("Findet Web-Oberflächen, die in Kali laufen, etwa auf localhost:8080.")
            }
            services.isEmpty() -> item { Hint("Gerade läuft kein Web-Dienst.") }
            else -> items(services, key = { "s${it.port}" }) { s ->
                LinkRow("${s.label} · Port ${s.port}", s.url.removePrefix("http://")) { open(s.url) }
            }
        }
        if (!status.scanning) {
            item {
                TextButton(onClick = { scope.launch { status.scanPorts() } }) {
                    Text(if (services == null) "Dienste suchen" else "Erneut suchen", color = Accent)
                }
            }
        }

        if (store.history.isNotEmpty()) {
            item { SectionTitle("Zuletzt besucht") }
            items(store.history.take(8), key = { "h" + it.url }) { v ->
                LinkRow(v.title, AddressInput.display(v.url)) { open(v.url) }
            }
        }

        item {
            Text(
                "Suche über ${store.engine.label} · Drittanbieter-Cookies " +
                    (if (store.thirdPartyCookies) "an" else "aus") + " · keine Nutzungsdaten an Google",
                color = TextTertiary, fontSize = 12.sp,
                modifier = Modifier.padding(top = 18.dp, bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text, style = MaterialTheme.typography.titleSmall, color = TextSecondary,
        modifier = Modifier.padding(top = 14.dp, bottom = 2.dp),
    )
}

@Composable
private fun Hint(text: String) {
    Text(text, color = TextTertiary, fontSize = 13.sp, modifier = Modifier.padding(vertical = 4.dp))
}

@Composable
private fun LinkRow(title: String, subtitle: String, onRemove: (() -> Unit)? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface1)
            .border(1.dp, Hairline, shape)
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = TextTertiary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onRemove != null) IconButtonPlain(Icons.Outlined.Close, "Entfernen", onRemove)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface1,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).navigationBarsPadding().padding(bottom = 12.dp)) {
            content()
        }
    }
}

@Composable
private fun TabsSheet(browser: BrowserViewModel, onDismiss: () -> Unit) {
    Sheet(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tabs", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { browser.newTab(); onDismiss() }) {
                Icon(Icons.Outlined.Add, null, tint = Accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Neuer Tab", color = Accent)
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
            items(browser.tabs, key = { it.id }) { t ->
                val activeTab = t.id == browser.active?.id
                LinkRow(
                    title = (if (activeTab) "● " else "") + t.title.ifBlank { if (t.onStartPage) "Startseite" else AddressInput.display(t.url) },
                    subtitle = if (t.onStartPage) "Neuer Tab" else AddressInput.display(t.url),
                    onRemove = { browser.closeTab(t) },
                ) {
                    browser.select(t)
                    onDismiss()
                }
            }
        }
    }
}

@Composable
private fun LibrarySheet(browser: BrowserViewModel, onDismiss: () -> Unit) {
    val store = browser.store
    var showHistory by rememberSaveable { mutableStateOf(store.bookmarks.isEmpty()) }
    val open = { url: String -> browser.active?.let { browser.load(it, url) }; onDismiss() }
    Sheet(onDismiss) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(!showHistory, { showHistory = false }, label = { Text("Lesezeichen") })
            FilterChip(showHistory, { showHistory = true }, label = { Text("Verlauf") })
            Spacer(Modifier.weight(1f))
            if (showHistory && store.history.isNotEmpty()) {
                TextButton(onClick = { store.clearHistory() }) { Text("Verlauf löschen", color = Accent) }
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
            if (showHistory) {
                if (store.history.isEmpty()) {
                    item { Hint(if (store.saveHistory) "Noch nichts besucht." else "Der Verlauf ist ausgeschaltet.") }
                }
                items(store.history, key = { "h" + it.url }) { v ->
                    LinkRow(v.title, AddressInput.display(v.url), onRemove = { store.removeVisit(v.url) }) { open(v.url) }
                }
            } else {
                if (store.bookmarks.isEmpty()) {
                    item { Hint("Noch keine Lesezeichen. Im Menü einer Seite: „Lesezeichen setzen“.") }
                }
                items(store.bookmarks, key = { "b" + it.url }) { b ->
                    LinkRow(b.title, AddressInput.display(b.url), onRemove = { store.removeBookmark(b.url) }) { open(b.url) }
                }
            }
        }
    }
}

@Composable
private fun SettingsSheet(browser: BrowserViewModel, onDismiss: () -> Unit) {
    val store = browser.store
    var advanced by rememberSaveable { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    Sheet(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Browser", style = MaterialTheme.typography.titleLarge)
            SwitchRow("Verlauf speichern", "Bleibt nur auf diesem Handy.", store.saveHistory) {
                store.saveHistory = it
            }
            OutlinedButton(onClick = { confirmClear = true }) { Text("Browserdaten löschen") }

            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { advanced = !advanced }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Erweitert", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(if (advanced) "ausblenden" else "anzeigen", color = Accent, fontSize = 13.sp)
            }
            if (advanced) {
                Text("Suchmaschine", color = TextSecondary, fontSize = 13.sp)
                SearchEngine.entries.forEach { engine ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { store.engine = engine },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(store.engine == engine, { store.engine = engine })
                        Column {
                            Text(engine.label)
                            Text(engine.hint, color = TextTertiary, fontSize = 12.sp)
                        }
                    }
                }
                SwitchRow("JavaScript", "Viele Web-Oberflächen brauchen es. Gilt nach dem Neuladen.", store.javaScript) {
                    store.javaScript = it; browser.applySettings()
                }
                SwitchRow(
                    "Drittanbieter-Cookies",
                    "Aus: Werbenetzwerke können dich nicht über Seiten hinweg verfolgen. Manche Anmeldungen über fremde Dienste brauchen sie.",
                    store.thirdPartyCookies,
                ) { store.thirdPartyCookies = it; browser.applySettings() }
                SwitchRow(
                    "Safe Browsing",
                    "Warnt vor bekannten Schadseiten. Fragt dafür bei Google mit gekürzten Prüfsummen der Adressen nach.",
                    store.safeBrowsing,
                ) { store.safeBrowsing = it; browser.applySettings() }
                TextButton(onClick = { browser.resetCertExceptions() }) {
                    Text("Zertifikats-Ausnahmen zurücksetzen", color = Accent)
                }
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Browserdaten löschen?") },
            text = { Text("Verlauf, Cookies, Anmeldungen und zwischengespeicherte Seiten werden gelöscht. Lesezeichen bleiben.") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; browser.clearData() }) {
                    Text("Löschen", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Abbrechen") } },
        )
    }
}

@Composable
private fun SwitchRow(title: String, text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(text, fontSize = 13.sp, color = TextSecondary)
        }
        Switch(checked, onChange)
    }
}

/** Zertifikat, Anmeldung und lang gedrückte Links. */
@Composable
private fun Prompts(browser: BrowserViewModel) {
    val clipboard = LocalClipboardManager.current
    browser.sslPrompt?.let { p ->
        AlertDialog(
            onDismissRequest = { browser.answerSsl(false) },
            title = { Text("Unsichere Verbindung zu ${p.host}") },
            text = {
                Text(
                    p.reason + " Bei eigenen Diensten wie Burp, einem Router oder einer Kali-Oberfläche ist das normal. " +
                        "Bei fremden Seiten lieber abbrechen.",
                )
            },
            confirmButton = { TextButton(onClick = { browser.answerSsl(true) }) { Text("Trotzdem öffnen", color = Warning) } },
            dismissButton = { TextButton(onClick = { browser.answerSsl(false) }) { Text("Abbrechen") } },
        )
    }
    browser.authPrompt?.let { p ->
        var user by remember(p) { mutableStateOf("") }
        var password by remember(p) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { browser.answerAuth(null, null) },
            title = { Text("Anmelden bei ${p.host}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (p.realm.isNotBlank()) Text(p.realm, color = TextSecondary, fontSize = 13.sp)
                    OutlinedTextField(user, { user = it }, label = { Text("Benutzername") }, singleLine = true)
                    OutlinedTextField(
                        password, { password = it }, label = { Text("Passwort") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                }
            },
            confirmButton = { TextButton(onClick = { browser.answerAuth(user, password) }) { Text("Anmelden") } },
            dismissButton = { TextButton(onClick = { browser.answerAuth(null, null) }) { Text("Abbrechen") } },
        )
    }
    browser.linkMenu?.let { url ->
        val close = { browser.linkMenu = null }
        AlertDialog(
            onDismissRequest = close,
            title = { Text(AddressInput.display(url), maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 16.sp) },
            text = {
                Column {
                    TextButton(onClick = { close(); browser.newTab(url) }) { Text("In neuem Tab öffnen") }
                    TextButton(onClick = { close(); clipboard.setText(AnnotatedString(url)) }) { Text("Link kopieren") }
                }
            },
            confirmButton = { TextButton(onClick = { close(); browser.active?.let { browser.load(it, url) } }) { Text("Öffnen") } },
            dismissButton = { TextButton(onClick = close) { Text("Abbrechen") } },
        )
    }
}

/** Datei-Auswahl für Upload-Felder auf Webseiten. */
@Composable
private fun FileChooser(browser: BrowserViewModel) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        browser.fileChooser?.first?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data))
        browser.fileChooser = null
    }
    val pending = browser.fileChooser
    LaunchedEffect(pending) {
        val (callback, params) = pending ?: return@LaunchedEffect
        runCatching { picker.launch(params.createIntent()) }.onFailure {
            callback.onReceiveValue(null)
            browser.fileChooser = null
        }
    }
}
