package de.kalipocket.app.desktop

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.kalipocket.app.kali.KaliEnvironment
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import kotlin.concurrent.thread

sealed interface DesktopState {
    data object Stopped : DesktopState
    data object Starting : DesktopState
    data object Running : DesktopState
    data class Failed(val message: String) : DesktopState
}

/**
 * Startet den grafischen Desktop in Kali (Xvnc und Openbox) und hält die
 * Verbindung dazu. Lebt in der Application, damit Programme weiterlaufen, auch
 * wenn Android die Oberfläche schließt. Öffentliche Methoden nur im Haupt-Thread.
 *
 * Der Server lauscht nur auf einem Unix-Socket im App-Speicher. Andere Apps und
 * Geräte im Netz kommen nicht an den Desktop.
 */
class DesktopManager(
    private val context: Context,
    private val env: KaliEnvironment,
    private val onRunningChanged: () -> Unit,
) {
    var state by mutableStateOf<DesktopState>(DesktopState.Stopped)
        private set
    val isActive: Boolean get() = state == DesktopState.Starting || state == DesktopState.Running

    /** Ansichten (Handy, Monitor), die nach jedem neuen Bild neu zeichnen. Aufruf im Lese-Thread. */
    private val frameListeners = java.util.concurrent.CopyOnWriteArraySet<() -> Unit>()

    private val main = Handler(Looper.getMainLooper())
    private var session: Session? = null
    private var wantedSize: Pair<Int, Int>? = null

    fun start() {
        if (isActive) return
        state = DesktopState.Starting
        session = Session().also { it.start() }
        onRunningChanged()
    }

    fun stop() = finish(session, DesktopState.Stopped)

    private fun finish(ended: Session?, newState: DesktopState) {
        if (ended == null || session !== ended) return
        session = null
        ended.close()
        state = newState
        onRunningChanged()
    }

    /** Startet ein grafisches Programm. Die Ausgabe landet in [LOG]. */
    fun launch(app: DesktopApp) { session?.launch(app.command) }

    /** Zeigt das Bild ab jetzt über [callback] an. Ohne Ansicht ruht die Übertragung. */
    fun attach(callback: () -> Unit) {
        frameListeners += callback
        session?.send { it.requestUpdate(incremental = true) }
    }

    fun detach(callback: () -> Unit) { frameListeners -= callback }

    /** Größe des Desktops in Bildpunkten, 0 vor dem ersten Bild. */
    fun size(): Pair<Int, Int> {
        var result = 0 to 0
        withBitmap { result = it.width to it.height }
        return result
    }

    /** Führt [block] mit dem aktuellen Bild aus. Es ändert sich währenddessen nicht. */
    fun withBitmap(block: (Bitmap) -> Unit) { session?.withBitmap(block) }

    fun resize(width: Int, height: Int) {
        wantedSize = width to height
        session?.send { it.resizeDesktop(width, height) }
    }

    fun pointer(x: Int, y: Int, buttons: Int) { session?.send { it.pointer(x, y, buttons) } }

    fun key(keysym: Int, down: Boolean) { session?.send { it.key(keysym, down) } }

    /** Tippt eine Taste, auf Wunsch mit gehaltenen [modifiers]. */
    fun tapKey(keysym: Int, modifiers: List<Int> = emptyList()) {
        modifiers.forEach { key(it, true) }
        key(keysym, true)
        key(keysym, false)
        modifiers.asReversed().forEach { key(it, false) }
    }

    /**
     * Holt das nächste Fenster nach vorn. Alt+Tab taugt dafür nicht: Die Fensterverwaltung
     * verpasst das schnelle Loslassen von Alt und bleibt dann in der Fensterauswahl hängen.
     */
    fun nextWindow() { session?.launch(NEXT_WINDOW) }

    /** Ein laufender Desktop: proot-Prozess, Verbindung und Bild. */
    private inner class Session : RfbListener {
        private val sender = Executors.newSingleThreadExecutor()
        private val lock = Any()
        private var bitmap: Bitmap? = null
        private var process: Process? = null
        private var socket: LocalSocket? = null
        private var connecting: RfbClient? = null
        @Volatile private var client: RfbClient? = null // erst nach der Anmeldung gesetzt
        @Volatile private var closed = false

        fun start() {
            thread(name = "kali-desktop") {
                val error = try {
                    val process = startProcess()
                    val socket = connect(process)
                    RfbClient(socket.inputStream, socket.outputStream, this).also { connecting = it }.run()
                    null
                } catch (e: Exception) {
                    if (!closed) Log.w("KaliPocket", "Desktop beendet", e)
                    e.message ?: e.javaClass.simpleName
                }
                main.post { finish(this, DesktopState.Failed(error.orEmpty())) }
            }
        }

        private fun startProcess(): Process {
            env.prepare()
            File(env.rootfs, SOCKET).delete()
            val started = ProcessBuilder(env.prootCommand(SCRIPT)).apply {
                environment().putAll(env.prootEnvironment())
                redirectErrorStream(true)
                redirectOutput(File(env.rootfs, LOG))
            }.start()
            synchronized(lock) {
                process = started
                if (closed) kill(started)
            }
            return started
        }

        private fun connect(process: Process): LocalSocket {
            val address = LocalSocketAddress(
                File(env.rootfs, SOCKET).absolutePath, LocalSocketAddress.Namespace.FILESYSTEM,
            )
            repeat(START_TIMEOUT_MS / 200) {
                if (closed) throw IOException("Abgebrochen")
                if (!process.isAlive) throw IOException("Der Grafikserver ist nicht gestartet. Details: /$LOG")
                val candidate = LocalSocket()
                try {
                    candidate.connect(address)
                    synchronized(lock) {
                        socket = candidate
                        if (closed) candidate.close()
                    }
                    return candidate
                } catch (_: IOException) {
                    candidate.close()
                    Thread.sleep(200)
                }
            }
            throw IOException("Der Grafikserver antwortet nicht. Details: /$LOG")
        }

        fun close() {
            closed = true
            frameListeners.forEach { it() }
            sender.shutdown()
            thread(name = "kali-desktop-stop") {
                synchronized(lock) {
                    runCatching { socket?.shutdownInput() } // weckt den Lese-Thread
                    runCatching { socket?.close() }
                    process?.let(::kill)
                }
            }
        }

        /** Ende der Eingabe beendet das Startskript, proot räumt dann alle Programme ab. */
        private fun kill(process: Process) {
            runCatching { process.outputStream.close() }
            thread(name = "kali-desktop-kill") {
                if (!process.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) process.destroy()
            }
        }

        fun launch(command: String) = post {
            process?.outputStream?.run {
                write((command.replace('\n', ' ') + "\n").toByteArray())
                flush()
            }
        }

        fun send(block: (RfbClient) -> Unit) = post { client?.let(block) }

        private fun post(block: () -> Unit) {
            if (closed) return
            sender.execute {
                // Bricht die Verbindung ab, meldet das schon der Lese-Thread.
                try { block() } catch (e: IOException) { if (!closed) Log.w("KaliPocket", "Desktop-Eingabe verloren", e) }
            }
        }

        fun withBitmap(block: (Bitmap) -> Unit) = synchronized(lock) { bitmap?.let(block) ?: Unit }

        override fun onConnected() {
            client = connecting
            main.post {
                if (session !== this) return@post
                state = DesktopState.Running
                wantedSize?.let { (w, h) -> send { it.resizeDesktop(w, h) } }
            }
        }

        override fun onResize(width: Int, height: Int) = synchronized(lock) {
            bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        }

        override fun onPixels(x: Int, y: Int, w: Int, h: Int, pixels: IntArray) = synchronized(lock) {
            bitmap?.setPixels(pixels, 0, w, x, y, w, h) ?: Unit
        }

        override fun onCopy(srcX: Int, srcY: Int, x: Int, y: Int, w: Int, h: Int) {
            if (w == 0 || h == 0) return
            synchronized(lock) {
                val target = bitmap ?: return
                // Quelle und Ziel dürfen sich überlappen, deshalb über eine Kopie.
                val part = Bitmap.createBitmap(target, srcX, srcY, w, h)
                val copy = if (part === target) target.copy(Bitmap.Config.ARGB_8888, false) else part
                Canvas(target).drawBitmap(copy, null, Rect(x, y, x + w, y + h), null)
                copy.recycle()
            }
        }

        override fun onFrame() {
            if (frameListeners.isEmpty()) return
            frameListeners.forEach { it() }
            send { it.requestUpdate(incremental = true) }
        }

        override fun onClipboard(text: String) {
            main.post {
                context.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("KaliPocket", text))
            }
        }
    }

    companion object {
        /**
         * Pakete für den vollwertigen XFCE-Desktop, wie ihn Kali selbst mitbringt, dazu
         * Dateimanager (Thunar, steckt in xfce4), Texteditor und Firefox.
         */
        val PACKAGES = listOf(
            "tigervnc-standalone-server", "dbus-x11", "fonts-dejavu-core",
            "xfce4", "xfce4-terminal", "mousepad", "kali-themes", "adwaita-icon-theme",
            "wmctrl", "x11-utils", "firefox-esr",
            // Kalis Standardleiste braucht diese Plugins, sonst bleibt sie leer und meldet Fehler.
            "xfce4-whiskermenu-plugin", "xfce4-cpugraph-plugin", "xfce4-genmon-plugin",
            "xfce4-notifyd", "xfce4-power-manager-plugins",
        )

        private const val START_TIMEOUT_MS = 30_000
        private const val SOCKET = "tmp/.kalipocket-desktop.sock"
        private const val LOG = "tmp/kalipocket-desktop.log"

        /** Aktiviert das Fenster nach dem gerade aktiven, Leiste und Hintergrund ausgenommen. */
        private const val NEXT_WINDOW =
            "a=\$((\$(xprop -root _NET_ACTIVE_WINDOW | awk '{print \$5}' | tr -d ,))); f=; n=; hit=; " +
                "for w in \$(wmctrl -l | awk '\$2 != -1 {print \$1}'); do [ -z \"\$f\" ] && f=\$w; " +
                "if [ -n \"\$hit\" ]; then n=\$w; break; fi; [ \$((w)) -eq \$a ] && hit=1; done; " +
                "[ -n \"\${n:-\$f}\" ] && wmctrl -i -a \"\${n:-\$f}\""

        /**
         * Startet Server und XFCE und führt danach jede Zeile der Eingabe als Programm aus.
         * Ohne MIT-SHM, weil proot gemeinsamen Speicher nicht zwischen Terminal und Desktop teilt.
         * Beim ersten Start bekommt XFCE die Standardleiste (sonst fragt es nach), den Kali-Look
         * und keine Fenstereffekte, weil es keine Grafikbeschleunigung gibt.
         */
        private val SCRIPT = """
            export XDG_RUNTIME_DIR=/tmp/runtime-root XDG_CURRENT_DESKTOP=XFCE XDG_SESSION_DESKTOP=xfce
            # Kalis Bildbibliothek (gdk-pixbuf mit glycin) startet jeden Bildlader in einer bwrap-Sandbox.
            # Unter proot geht bwrap nicht, glycin merkt das nicht, und Leiste, Dateimanager und
            # Hintergrund stürzen ab: Der Desktop bleibt schwarz. Der Ersatz in /usr/local/bin steht im
            # PATH vorn, startet das Programm ohne Sandbox und übersteht Updates von bubblewrap.
            if ! /usr/bin/bwrap --ro-bind / / true 2>/dev/null; then
                mkdir -p /usr/local/bin
                cat > /usr/local/bin/bwrap <<'EOF'
            #!/bin/sh
            # KaLux: bwrap geht unter proot nicht. Startet das Programm ohne Sandbox.
            while [ ${'$'}# -gt 0 ]; do
                case "${'$'}1" in
                    --) shift; break ;;
                    --setenv) export "${'$'}2=${'$'}3"; shift 3 ;;
                    --unsetenv|--chdir|--dev|--proc|--tmpfs|--dir|--seccomp|--add-seccomp-fd|--info-fd|--json-status-fd|--block-fd|--sync-fd|--userns|--userns2|--pidns|--uid|--gid|--hostname|--perms|--size|--remount-ro|--exec-label|--file-label|--cap-add|--cap-drop|--lock-file|--args) shift 2 ;;
                    --bind|--bind-try|--ro-bind|--ro-bind-try|--dev-bind|--dev-bind-try|--symlink|--chmod|--file|--bind-data|--ro-bind-data|--bind-fd|--ro-bind-fd) shift 3 ;;
                    --clearenv) shift ;;
                    --*) shift ;;
                    *) break ;;
                esac
            done
            exec "${'$'}@"
            EOF
                chmod 755 /usr/local/bin/bwrap
            fi
            mkdir -p -m 700 "${'$'}XDG_RUNTIME_DIR"
            mkdir -p -m 1777 /tmp/.X11-unix
            number="${'$'}{DISPLAY#:}"
            rm -f "/tmp/.X${'$'}number-lock" "/tmp/.X11-unix/X${'$'}number"
            Xvnc "${'$'}DISPLAY" -geometry 720x1280 -depth 24 -dpi 96 -rfbport -1 -rfbunixpath /$SOCKET \
                -SecurityTypes None -nolisten tcp -nolisten local -extension MIT-SHM -SendPrimary=0 </dev/null &
            server=${'$'}!
            for i in ${'$'}(seq 100); do
                [ -S "/tmp/.X11-unix/X${'$'}number" ] && break
                kill -0 "${'$'}server" 2>/dev/null || exit 1
                sleep 0.1
            done
            eval "${'$'}(dbus-launch --sh-syntax)"
            q() { xfconf-query -c "${'$'}1" -p "${'$'}2" -n -t "${'$'}3" -s "${'$'}4" 2>/dev/null; }
            conf="${'$'}HOME/.config/xfce4/xfconf/xfce-perchannel-xml"
            mkdir -p "${'$'}conf"
            [ -f "${'$'}conf/xfce4-panel.xml" ] || cp /etc/xdg/xfce4/panel/default.xml "${'$'}conf/xfce4-panel.xml"
            q xfwm4 /general/use_compositing bool false
            q xfce4-session /general/SaveOnExit bool false
            if [ ! -e "${'$'}HOME/.config/kalux-desktop-look" ]; then
                if [ -d /usr/share/themes/Kali-Dark ]; then
                    q xsettings /Net/ThemeName string Kali-Dark
                    q xfwm4 /general/theme string Kali-Dark
                fi
                for icons in Flat-Remix-Blue-Dark Adwaita; do
                    [ -d "/usr/share/icons/${'$'}icons" ] && { q xsettings /Net/IconThemeName string "${'$'}icons"; break; }
                done
                for image in /usr/share/backgrounds/kali-16x9/default /usr/share/backgrounds/kali/*; do
                    [ -f "${'$'}image" ] || continue
                    q xfce4-desktop /backdrop/screen0/monitorVNC-0/workspace0/last-image string "${'$'}image"
                    break
                done
                touch "${'$'}HOME/.config/kalux-desktop-look"
            fi
            # Leere Menüeinträge (von einer früheren, fehlerhaften Programmanpassung) stören das Menü.
            find "${'$'}HOME/.local/share/applications" -name '*.desktop' -empty -delete 2>/dev/null
            xfce4-session </dev/null &
            while IFS= read -r line; do
                # script gibt dem Programm ein Pseudo-Terminal, ohne das manche Terminalprogramme nicht starten
                setsid script -qec "${'$'}line" /dev/null </dev/null &
            done
        """.trimIndent()
    }
}
