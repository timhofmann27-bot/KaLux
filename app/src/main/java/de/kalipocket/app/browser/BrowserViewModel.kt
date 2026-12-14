package de.kalipocket.app.browser

import android.annotation.SuppressLint
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Message
import android.webkit.CookieManager
import android.webkit.HttpAuthHandler
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebViewDatabase
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.kalipocket.app.KaliApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Ein offener Tab. Leere [url] heißt: Startseite mit Lesezeichen und Diensten. */
class BrowserTab(val id: Long, val webView: WebView) {
    var url by mutableStateOf("")
    var title by mutableStateOf("")
    var progress by mutableIntStateOf(100)
    var canGoBack by mutableStateOf(false)
    var canGoForward by mutableStateOf(false)
    val loading get() = progress < 100
    val onStartPage get() = url.isEmpty() || url == "about:blank"
}

/** Zertifikat ungültig, Nutzer entscheidet. */
class SslPrompt(val host: String, val reason: String, val handler: SslErrorHandler)

/** Seite verlangt Benutzername und Passwort (HTTP Basic). */
class AuthPrompt(val host: String, val realm: String, val handler: HttpAuthHandler)

/**
 * Tabs und WebViews des eingebauten Browsers. Lebt so lange wie die Activity,
 * damit offene Seiten erhalten bleiben, wenn man zum Startbildschirm wechselt.
 *
 * Datenschutz: keine Telemetrie (Metrics-Opt-out im Manifest), keine
 * Drittanbieter-Cookies, kein Zugriff auf Kamera, Mikrofon oder Standort,
 * kein Dateizugriff aus Webseiten heraus.
 */
class BrowserViewModel(app: Application) : AndroidViewModel(app) {
    private val kali = app as KaliApp
    val store = BrowserStore(app)
    val status get() = kali.status

    val tabs = mutableStateListOf<BrowserTab>()
    var activeId by mutableStateOf(-1L)
        private set
    val active: BrowserTab? get() = tabs.firstOrNull { it.id == activeId } ?: tabs.lastOrNull()

    var sslPrompt by mutableStateOf<SslPrompt?>(null)
    var authPrompt by mutableStateOf<AuthPrompt?>(null)
    /** Lang gedrückter Link. */
    var linkMenu by mutableStateOf<String?>(null)
    /** Wartende Datei-Auswahl für ein <input type=file>. */
    var fileChooser by mutableStateOf<Pair<ValueCallback<Array<Uri>?>, WebChromeClient.FileChooserParams>?>(null)

    /** Hosts, deren ungültiges Zertifikat in dieser Sitzung erlaubt wurde. */
    private val allowedCertHosts = mutableSetOf<String>()
    private var nextId = 1L
    private var context: Context = app

    /** Die Activity wechselt, z. B. nach Drehen: Dialoge der Seiten brauchen sie. */
    fun attach(activity: Context) {
        context = activity
        tabs.forEach { (it.webView.context as? MutableContextWrapper)?.baseContext = activity }
        if (tabs.isEmpty()) newTab()
    }

    fun select(tab: BrowserTab) {
        active?.webView?.onPause()
        activeId = tab.id
        tab.webView.onResume()
    }

    fun newTab(url: String? = null): BrowserTab {
        val tab = BrowserTab(nextId++, createWebView())
        configure(tab)
        tabs += tab
        select(tab)
        if (url != null) load(tab, url)
        return tab
    }

    fun closeTab(tab: BrowserTab) {
        tabs.remove(tab)
        tab.webView.apply { stopLoading(); (parent as? android.view.ViewGroup)?.removeView(this); destroy() }
        if (tabs.isEmpty()) newTab() else if (activeId == tab.id) select(tabs.last())
    }

    /** Text aus der Adresszeile öffnen. */
    fun go(text: String) {
        val tab = active ?: newTab()
        val url = AddressInput.resolve(text, store.engine)
        if (url.isNotEmpty()) load(tab, url)
    }

    fun load(tab: BrowserTab, url: String) {
        tab.url = url
        tab.progress = 0
        tab.webView.loadUrl(url)
    }

    fun goStartPage(tab: BrowserTab) {
        tab.webView.stopLoading()
        tab.webView.loadUrl("about:blank")
        tab.url = ""
        tab.title = ""
        tab.progress = 100
    }

    /** Einstellungen geändert: auf alle offenen Tabs anwenden. */
    fun applySettings() = tabs.forEach { applySettings(it.webView) }

    /** Verlauf, Cookies, Cache, Formulardaten und gespeicherte Webseiten-Daten löschen. */
    fun clearData() {
        store.clearHistory()
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        @Suppress("DEPRECATION")
        WebViewDatabase.getInstance(getApplication()).apply { clearHttpAuthUsernamePassword(); clearFormData() }
        allowedCertHosts.clear()
        tabs.forEach { it.webView.clearCache(true); it.webView.clearHistory() }
        toast("Browserdaten gelöscht")
    }

    fun resetCertExceptions() {
        allowedCertHosts.clear()
        toast("Zertifikats-Ausnahmen zurückgesetzt")
    }

    fun answerSsl(proceed: Boolean) {
        val prompt = sslPrompt ?: return
        sslPrompt = null
        if (proceed) {
            allowedCertHosts += prompt.host
            prompt.handler.proceed()
        } else {
            prompt.handler.cancel()
        }
    }

    fun answerAuth(user: String?, password: String?) {
        val prompt = authPrompt ?: return
        authPrompt = null
        if (user != null && password != null) prompt.handler.proceed(user, password) else prompt.handler.cancel()
    }

    override fun onCleared() {
        tabs.forEach { it.webView.destroy() }
        tabs.clear()
    }

    private fun createWebView(): WebView = WebView(MutableContextWrapper(context))

    @SuppressLint("SetJavaScriptEnabled")
    private fun applySettings(view: WebView) = view.settings.apply {
        javaScriptEnabled = store.javaScript
        domStorageEnabled = true
        allowFileAccess = false
        allowContentAccess = false
        @Suppress("DEPRECATION")
        allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        allowUniversalAccessFromFileURLs = false
        setGeolocationEnabled(false)
        setSupportMultipleWindows(true)
        javaScriptCanOpenWindowsAutomatically = false
        builtInZoomControls = true
        displayZoomControls = false
        useWideViewPort = true
        loadWithOverviewMode = true
        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        @Suppress("DEPRECATION")
        saveFormData = false
        if (Build.VERSION.SDK_INT >= 26) safeBrowsingEnabled = store.safeBrowsing
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(view, store.thirdPartyCookies)
        }
    }

    private fun configure(tab: BrowserTab) {
        val view = tab.webView
        applySettings(view)
        view.setBackgroundColor(android.graphics.Color.WHITE)
        view.webViewClient = Client(tab)
        view.webChromeClient = Chrome(tab)
        view.setDownloadListener { url, userAgent, disposition, mime, _ -> download(url, userAgent, disposition, mime) }
        view.setOnLongClickListener {
            val hit = view.hitTestResult
            if (hit.type == WebView.HitTestResult.SRC_ANCHOR_TYPE && !hit.extra.isNullOrEmpty()) {
                linkMenu = hit.extra
                true
            } else {
                false
            }
        }
    }

    private fun updateNav(tab: BrowserTab) {
        tab.canGoBack = tab.webView.canGoBack()
        tab.canGoForward = tab.webView.canGoForward()
    }

    private inner class Client(private val tab: BrowserTab) : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val uri = request.url
            return when (uri.scheme?.lowercase()) {
                "http", "https", "about", "data", "blob" -> false
                else -> { openExternal(uri); true }
            }
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            if (url != "about:blank") tab.url = url
            updateNav(tab)
        }

        override fun onPageFinished(view: WebView, url: String) {
            updateNav(tab)
            if (url != "about:blank") store.recordVisit(view.title.orEmpty(), url)
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            if (url != "about:blank") tab.url = url
            updateNav(tab)
        }

        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            val host = AddressInput.host(error.url)
            if (host in allowedCertHosts) { handler.proceed(); return }
            val reason = when (error.primaryError) {
                SslError.SSL_UNTRUSTED -> "Das Zertifikat ist selbst ausgestellt oder stammt von keiner bekannten Stelle."
                SslError.SSL_EXPIRED -> "Das Zertifikat ist abgelaufen."
                SslError.SSL_IDMISMATCH -> "Das Zertifikat gehört zu einer anderen Adresse."
                SslError.SSL_NOTYETVALID -> "Das Zertifikat ist noch nicht gültig."
                else -> "Das Zertifikat ist ungültig."
            }
            sslPrompt?.handler?.cancel()
            sslPrompt = SslPrompt(host, reason, handler)
        }

        override fun onReceivedHttpAuthRequest(view: WebView, handler: HttpAuthHandler, host: String, realm: String) {
            authPrompt?.handler?.cancel()
            authPrompt = AuthPrompt(host, realm, handler)
        }
    }

    private inner class Chrome(private val tab: BrowserTab) : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            tab.progress = newProgress
            updateNav(tab)
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            if (view.url != "about:blank") tab.title = title.orEmpty()
        }

        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
            // Nur Fenster, die der Nutzer selbst angestoßen hat (Link mit target=_blank).
            if (!isUserGesture) return false
            val fresh = newTab()
            fresh.progress = 0
            (resultMsg.obj as WebView.WebViewTransport).webView = fresh.webView
            resultMsg.sendToTarget()
            return true
        }

        override fun onCloseWindow(window: WebView) {
            tabs.firstOrNull { it.webView == window }?.let { closeTab(it) }
        }

        override fun onShowFileChooser(
            view: WebView,
            callback: ValueCallback<Array<Uri>>,
            params: FileChooserParams,
        ): Boolean {
            fileChooser?.first?.onReceiveValue(null)
            @Suppress("UNCHECKED_CAST")
            fileChooser = (callback as ValueCallback<Array<Uri>?>) to params
            return true
        }

        // Kamera, Mikrofon und Co. gibt es für Webseiten nicht.
        override fun onPermissionRequest(request: PermissionRequest) = request.deny()
    }

    private fun openExternal(uri: Uri) {
        val intent = if (uri.scheme == "intent") {
            runCatching { Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME) }.getOrNull()?.apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                component = null
                selector = null
            }
        } else {
            Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
        } ?: return
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            val fallback = intent.getStringExtra("browser_fallback_url")
            if (fallback != null && (fallback.startsWith("https://") || fallback.startsWith("http://"))) {
                active?.let { load(it, fallback) }
            } else {
                toast("Keine App für diesen Link gefunden")
            }
        }
    }

    /** Lädt eine Datei nach /root/Downloads in Kali, damit Tools sie gleich finden. */
    private fun download(url: String, userAgent: String, disposition: String?, mime: String?) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            toast("Dieser Download wird noch nicht unterstützt")
            return
        }
        val dir = File(kali.env.rootfs, "root/Downloads")
        val name = URLUtil.guessFileName(url, disposition, mime)
        toast("Lade $name …")
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    dir.mkdirs()
                    var target = File(dir, name)
                    var n = 1
                    while (target.exists()) target = File(dir, "${name.substringBeforeLast('.')}-${n++}" +
                        (if (name.contains('.')) "." + name.substringAfterLast('.') else ""))
                    val conn = URL(url).openConnection() as HttpURLConnection
                    conn.setRequestProperty("User-Agent", userAgent)
                    CookieManager.getInstance().getCookie(url)?.let { conn.setRequestProperty("Cookie", it) }
                    conn.inputStream.use { input -> target.outputStream().use { input.copyTo(it) } }
                    conn.disconnect()
                    target.name
                }
            }
            result.fold(
                onSuccess = { toast("Gespeichert in Kali unter /root/Downloads/$it") },
                onFailure = { toast("Download fehlgeschlagen: ${it.message ?: it.javaClass.simpleName}") },
            )
        }
    }

    private fun toast(text: String) = Toast.makeText(getApplication(), text, Toast.LENGTH_SHORT).show()

}
