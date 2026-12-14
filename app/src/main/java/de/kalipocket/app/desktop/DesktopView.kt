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
import kotlin.math.roundToInt

/**
 * Zeigt den Kali-Desktop und reicht Finger, Maus und Tastatur weiter.
 * Was Finger bewirken, bestimmt der [TouchMode].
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
        set(value) { field = value; gestures.offsetY = value }

    private val gestures = TouchGestures(
        slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat(),
        scrollStep = SCROLL_STEP_DP * density,
        doubleTapMs = ViewConfiguration.getDoubleTapTimeout().toLong(),
        openKeyboard = ::showKeyboard,
        pointer = desktop::pointer,
    )

    var touchMode by mutableStateOf(
        TouchMode.entries.find { it.name == prefs.getString("touchMode", null) } ?: TouchMode.Touch
    )
        private set

    fun switchTouchMode() {
        removeCallbacks(longPress)
        touchMode = if (touchMode == TouchMode.Touch) TouchMode.Trackpad else TouchMode.Touch
        gestures.mode = touchMode
        prefs.edit().putString("touchMode", touchMode.name).apply()
    }

    init {
        gestures.mode = touchMode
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
        keepVisible(gestures.y)
    }

    private val fit = Runnable { fitDesktop() }

    /**
     * Passt die Auflösung des Desktops an. Verdeckt nur die Tastatur einen Teil,
     * bleibt die Höhe und das Bild wird verschoben.
     */
    private fun fitDesktop() {
        if (width == 0 || height == 0) return
        val first = desktopWidth == 0
        val w = (width / zoom).roundToInt()
        val keyboardOpen = ViewCompat.getRootWindowInsets(this)?.isVisible(WindowInsetsCompat.Type.ime()) == true
        val h = (height / zoom).roundToInt().let { if (keyboardOpen) maxOf(it, desktopHeight) else it }
        if (w != desktopWidth || h != desktopHeight) {
            desktopWidth = w
            desktopHeight = h
            desktop.resize(w, h)
        }
        gestures.zoom = zoom
        gestures.width = w
        gestures.height = h
        if (first && touchMode == TouchMode.Trackpad) gestures.center() // sonst sucht man den Zeiger
        keepVisible(gestures.y)
    }

    /** Verschiebt das Bild so, dass die Desktop-Zeile [y] zu sehen ist. */
    private fun keepVisible(y: Int) {
        val hidden = maxOf(0f, desktopHeight * zoom - height)
        offsetY = (y * zoom - height + 48 * density).coerceIn(0f, hidden)
        invalidate()
    }

    /** Schiebt das Bild bei offener Tastatur nur so weit, dass der Zeiger zu sehen bleibt. */
    private fun followPointer() {
        val top = gestures.y * zoom
        val margin = 48 * density
        val hidden = maxOf(0f, desktopHeight * zoom - height)
        val target = offsetY.coerceAtMost(top - margin).coerceAtLeast(top + margin - height).coerceIn(0f, hidden)
        if (target != offsetY) {
            offsetY = target
            invalidate()
        }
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

    private val longPress = Runnable {
        if (gestures.longPress()) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    private fun cancelGesture() {
        removeCallbacks(longPress)
        gestures.cancel()
    }

    @SuppressLint("ClickableViewAccessibility") // Das Bild selbst kennt keine Bedienelemente
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.isFromSource(InputDevice.SOURCE_MOUSE)) return onMouse(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                requestFocus()
                removeCallbacks(longPress)
                gestures.down(event.x, event.y, event.eventTime)
                postDelayed(longPress, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                cancelGesture()
                if (event.pointerCount == 2) gestures.secondFinger(event.getX(0), event.getY(0))
            }
            MotionEvent.ACTION_MOVE -> {
                gestures.move(event.x, event.y)
                if (!gestures.pending) removeCallbacks(longPress)
                if (touchMode == TouchMode.Trackpad) followPointer()
            }
            // Der verbleibende Finger liegt woanders und würde sonst einen Sprung auslösen.
            MotionEvent.ACTION_POINTER_UP -> cancelGesture()
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPress)
                gestures.up(event.eventTime)
            }
            MotionEvent.ACTION_CANCEL -> cancelGesture()
        }
        return true
    }

    private fun onMouse(event: MotionEvent): Boolean {
        val state = event.buttonState
        var buttons = 0
        if (state and MotionEvent.BUTTON_PRIMARY != 0) buttons = buttons or TouchGestures.LEFT
        if (state and MotionEvent.BUTTON_TERTIARY != 0) buttons = buttons or TouchGestures.MIDDLE
        if (state and MotionEvent.BUTTON_SECONDARY != 0) buttons = buttons or TouchGestures.RIGHT
        gestures.moveTo(event.x, event.y, buttons)
        return true
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (!event.isFromSource(InputDevice.SOURCE_MOUSE)) return super.onGenericMotionEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_SCROLL) {
            gestures.moveTo(event.x, event.y)
            val up = event.getAxisValue(MotionEvent.AXIS_VSCROLL) > 0
            gestures.click(if (up) TouchGestures.WHEEL_UP else TouchGestures.WHEEL_DOWN)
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
        const val SCROLL_STEP_DP = 20f
    }
}
