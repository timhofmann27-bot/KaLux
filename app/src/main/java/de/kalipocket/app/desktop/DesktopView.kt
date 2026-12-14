package de.kalipocket.app.desktop

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.text.InputType
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Zeigt den Kali-Desktop und macht aus Fingern eine Maus:
 * Tippen = Linksklick, lange drücken = Rechtsklick, ziehen = ziehen mit
 * gedrückter Taste, zwei Finger = scrollen.
 */
class DesktopView(context: Context, private val desktop: DesktopManager) : View(context) {
    private val prefs = context.getSharedPreferences("desktop", Context.MODE_PRIVATE)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val transform = Matrix()
    private val frameCallback: () -> Unit = { postInvalidateOnAnimation() }
    private val density = resources.displayMetrics.density

    /** Strg und Alt aus der Zusatzleiste gelten für die nächste Taste. */
    var ctrl by mutableStateOf(false)
    var alt by mutableStateOf(false)

    /** Vergrößerung: Bildschirmpunkte je Desktop-Punkt. */
    private var zoom = prefs.getFloat("zoom", density / 1.6f)
    private var desktopWidth = 0
    private var desktopHeight = 0
    private var offsetY = 0f

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        keepScreenOn = true
        setBackgroundColor(Color.BLACK)
    }

    fun changeZoom(larger: Boolean) {
        zoom = (zoom * if (larger) 1.2f else 1 / 1.2f).coerceIn(1f, density * 2)
        prefs.edit().putFloat("zoom", zoom).apply()
        fitDesktop()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        desktop.attach(frameCallback)
        requestFocus()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(fit)
        cancelGesture()
        desktop.detach(frameCallback)
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        // Tastatur und Drehen ändern die Größe in vielen kleinen Schritten.
        removeCallbacks(fit)
        postDelayed(fit, if (oldw == 0) 0 else 250)
        keepVisible(lastY)
    }

    private val fit = Runnable { fitDesktop() }

    /**
     * Passt die Auflösung des Desktops an. Verdeckt nur die Tastatur einen Teil,
     * bleibt die Höhe und das Bild wird verschoben.
     */
    private fun fitDesktop() {
        if (width == 0 || height == 0) return
        val w = (width / zoom).roundToInt()
        val keyboardOpen = ViewCompat.getRootWindowInsets(this)?.isVisible(WindowInsetsCompat.Type.ime()) == true
        val h = (height / zoom).roundToInt().let { if (keyboardOpen) maxOf(it, desktopHeight) else it }
        if (w != desktopWidth || h != desktopHeight) {
            desktopWidth = w
            desktopHeight = h
            desktop.resize(w, h)
        }
        keepVisible(lastY)
    }

    /** Verschiebt das Bild so, dass die Desktop-Zeile [y] zu sehen ist. */
    private fun keepVisible(y: Int) {
        val hidden = maxOf(0f, desktopHeight * zoom - height)
        offsetY = (y * zoom - height + 48 * density).coerceIn(0f, hidden)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.clipRect(0, 0, width, height) // Compose schneidet nicht selbst ab
        desktop.withBitmap { bitmap ->
            transform.setScale(zoom, zoom)
            transform.postTranslate(0f, -offsetY)
            canvas.drawBitmap(bitmap, transform, paint)
        }
    }

    // --- Finger und Maus ---

    private enum class Gesture { None, Pending, Drag, Scroll }

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var gesture = Gesture.None
    private var startX = 0f
    private var startY = 0f
    private var scrollY = 0f
    private var lastX = 0
    private var lastY = 0
    private var lastTapTime = 0L

    private val longPress = Runnable {
        if (gesture != Gesture.Pending) return@Runnable
        gesture = Gesture.None
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        move(startX, startY)
        click(RIGHT)
    }

    private fun move(x: Float, y: Float, buttons: Int = 0) {
        lastX = (x / zoom).toInt()
        lastY = ((y + offsetY) / zoom).toInt()
        desktop.pointer(lastX, lastY, buttons)
    }

    private fun click(button: Int) {
        desktop.pointer(lastX, lastY, button)
        desktop.pointer(lastX, lastY, 0)
    }

    private fun cancelGesture() {
        removeCallbacks(longPress)
        if (gesture == Gesture.Drag) desktop.pointer(lastX, lastY, 0)
        gesture = Gesture.None
    }

    @SuppressLint("ClickableViewAccessibility") // Das Bild selbst kennt keine Bedienelemente
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.isFromSource(InputDevice.SOURCE_MOUSE)) return onMouse(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                requestFocus()
                gesture = Gesture.Pending
                startX = event.x
                startY = event.y
                postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                cancelGesture()
                if (event.pointerCount == 2) {
                    gesture = Gesture.Scroll
                    scrollY = event.getY(0)
                    move(event.getX(0), event.getY(0))
                }
            }
            MotionEvent.ACTION_MOVE -> onMove(event)
            MotionEvent.ACTION_UP -> {
                if (gesture == Gesture.Pending) tap(event.eventTime)
                cancelGesture()
            }
            MotionEvent.ACTION_CANCEL -> cancelGesture()
        }
        return true
    }

    private fun onMove(event: MotionEvent) {
        when (gesture) {
            Gesture.Pending -> if (hypot(event.x - startX, event.y - startY) > slop) {
                removeCallbacks(longPress)
                gesture = Gesture.Drag
                move(startX, startY)
                move(startX, startY, LEFT)
                move(event.x, event.y, LEFT)
            }
            Gesture.Drag -> move(event.x, event.y, LEFT)
            Gesture.Scroll -> {
                val step = SCROLL_STEP_DP * density
                while (abs(event.getY(0) - scrollY) >= step) {
                    val down = event.getY(0) > scrollY
                    click(if (down) WHEEL_UP else WHEEL_DOWN)
                    scrollY += if (down) step else -step
                }
            }
            Gesture.None -> Unit
        }
    }

    private fun tap(time: Long) {
        // Beim Doppeltippen trifft der Finger nie genau dieselbe Stelle, X11 verlangt das aber.
        val x = (startX / zoom).toInt()
        val y = ((startY + offsetY) / zoom).toInt()
        val near = hypot((x - lastX).toFloat(), (y - lastY).toFloat()) * zoom < slop * 3
        if (!near || time - lastTapTime > ViewConfiguration.getDoubleTapTimeout()) move(startX, startY)
        lastTapTime = time
        click(LEFT)
    }

    private fun onMouse(event: MotionEvent): Boolean {
        val state = event.buttonState
        var buttons = 0
        if (state and MotionEvent.BUTTON_PRIMARY != 0) buttons = buttons or LEFT
        if (state and MotionEvent.BUTTON_TERTIARY != 0) buttons = buttons or MIDDLE
        if (state and MotionEvent.BUTTON_SECONDARY != 0) buttons = buttons or RIGHT
        move(event.x, event.y, buttons)
        return true
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (!event.isFromSource(InputDevice.SOURCE_MOUSE)) return super.onGenericMotionEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_SCROLL) {
            move(event.x, event.y)
            click(if (event.getAxisValue(MotionEvent.AXIS_VSCROLL) > 0) WHEEL_UP else WHEEL_DOWN)
            return true
        }
        return onMouse(event)
    }

    // --- Tastatur ---

    fun showKeyboard() {
        requestFocus()
        context.getSystemService(InputMethodManager::class.java).showSoftInput(this, 0)
    }

    fun hideKeyboard() {
        context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0)
    }

    /** Tippt eine Taste samt vorgemerktem Strg und Alt. */
    fun sendKey(keysym: Int) {
        if (alt && keysym == Keysyms.TAB) desktop.nextWindow()
        else desktop.tapKey(keysym, buildList {
            if (ctrl) add(Keysyms.CONTROL)
            if (alt) add(Keysyms.ALT)
        })
        ctrl = false
        alt = false
    }

    fun sendText(text: CharSequence) = text.toString().replace("\r\n", "\n").codePoints().forEach { cp ->
        Keysyms.ofCodePoint(cp)?.let(::sendKey)
    }

    override fun onCheckIsTextEditor() = true

    override fun onCreateInputConnection(attrs: EditorInfo): InputConnection {
        // Wie im Terminal: Ohne diesen Typ sammeln viele Tastaturen ganze Wörter.
        attrs.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        attrs.imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_FLAG_NO_EXTRACT_UI or
            EditorInfo.IME_ACTION_NONE
        return object : BaseInputConnection(this, true) {
            override fun commitText(text: CharSequence, newCursorPosition: Int): Boolean {
                editable?.clear()
                sendText(text)
                return true
            }

            override fun finishComposingText(): Boolean {
                val pending = editable?.toString().orEmpty()
                super.finishComposingText()
                editable?.clear()
                sendText(pending)
                return true
            }

            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                repeat(beforeLength) { sendKey(Keysyms.BACKSPACE) }
                repeat(afterLength) { sendKey(Keysyms.DELETE) }
                return true
            }
        }
    }

    /** Gedrückte Tasten einer echten Tastatur, damit das Loslassen dieselbe Taste trifft. */
    private val pressed = mutableMapOf<Int, Int>()

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.isSystem) return super.onKeyDown(keyCode, event)
        // Strg und Alt gehen als eigene Tasten an den Desktop, hier zählt nur das Grundzeichen.
        val plainMeta = event.metaState and (KeyEvent.META_CTRL_MASK or KeyEvent.META_ALT_LEFT_ON).inv()
        val keysym = Keysyms.ofKeyCode(keyCode)
            ?: Keysyms.ofCodePoint(event.getUnicodeChar(plainMeta))
            ?: return super.onKeyDown(keyCode, event)
        if (ctrl || alt) {
            sendKey(keysym)
        } else {
            pressed[keyCode] = keysym
            desktop.key(keysym, true)
        }
        return true
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val keysym = pressed.remove(keyCode) ?: return super.onKeyUp(keyCode, event)
        desktop.key(keysym, false)
        return true
    }

    private companion object {
        const val LEFT = 1
        const val MIDDLE = 2
        const val RIGHT = 4
        const val WHEEL_UP = 8
        const val WHEEL_DOWN = 16
        const val SCROLL_STEP_DP = 20f
    }
}
