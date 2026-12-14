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

    /** Wird nach jedem neuen Bild aufgerufen, im Lese-Thread. */
    @Volatile private var onFrame: (() -> Unit)? = null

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
        onFrame = callback
        session?.send { it.requestUpdate(incremental = true) }
    }

    fun detach(callback: () -> Unit) { if (onFrame === callback) onFrame = null }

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
     * Holt das nächste Fenster nach vorn. Alt+Tab taugt dafür nicht: Openbox verpasst
     * das schnelle Loslassen von Alt und bleibt dann in der Fensterauswahl hängen.
     */
    fun nextWindow() = tapKey(Keysyms.F1 + 11, listOf(Keysyms.SUPER))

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
            onFrame?.invoke()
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
            val callback = this@DesktopManager.onFrame ?: return
            callback()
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
        /** Pakete, die der Desktop in Kali braucht. */
        val PACKAGES = listOf("tigervnc-standalone-server", "openbox", "xterm", "dbus-x11", "fonts-dejavu-core")
        val INSTALL_COMMAND =
            "apt update && DEBIAN_FRONTEND=noninteractive apt install -y --no-install-recommends ${PACKAGES.joinToString(" ")}"

        private const val START_TIMEOUT_MS = 30_000
        private const val SOCKET = "tmp/.kalipocket-desktop.sock"
        private const val LOG = "tmp/kalipocket-desktop.log"

        /**
         * Startet Server und Fensterverwaltung und führt danach jede Zeile der
         * Eingabe als Programm aus. Ohne MIT-SHM, weil proot gemeinsamen Speicher
         * nicht zwischen Terminal und Desktop teilt.
         */
        private val SCRIPT = """
            export XDG_RUNTIME_DIR=/tmp/runtime-root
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
            sed -e 's|</applications>|<application type="normal"><maximized>yes</maximized></application></applications>|' \
                -e 's|</keyboard>|<keybind key="W-F12"><action name="NextWindow"><interactive>no</interactive><dialog>none</dialog><linear>yes</linear></action></keybind></keyboard>|' \
                /etc/xdg/openbox/rc.xml > /tmp/kalipocket-openbox.xml
            openbox --config-file /tmp/kalipocket-openbox.xml </dev/null &
            while IFS= read -r line; do
                # script gibt dem Programm ein Pseudo-Terminal, ohne das xterm nicht startet
                setsid script -qec "${'$'}line" /dev/null </dev/null &
            done
        """.trimIndent()
    }
}
