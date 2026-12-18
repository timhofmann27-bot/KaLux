package de.kalipocket.app.desktop

import kotlin.math.abs
import kotlin.math.hypot

/** Wie Finger den Mauszeiger steuern. */
enum class TouchMode(val help: String) {
    /** Der Zeiger springt zum Finger, Wischen dreht das Mausrad. */
    Touch("Touch: Tippen = Klick an der Stelle, Wischen = scrollen, lange drücken = Rechtsklick, lange drücken und ziehen = markieren oder verschieben."),

    /** Der Finger schiebt den Zeiger wie auf einem Laptop-Trackpad. */
    Trackpad("Trackpad: Wischen = Mauszeiger bewegen, Tippen = Klick, doppelt tippen = Tastatur, zwei Finger = scrollen, lange drücken = Rechtsklick, lange drücken und ziehen = markieren oder verschieben."),
}

/**
 * Macht aus Fingern eine Maus. Eingaben in Bildschirmpunkten, [pointer] bekommt
 * Desktop-Punkte und gedrückte Tasten. Kennt kein Android, damit es testbar bleibt.
 */
class TouchGestures(
    private val slop: Float,
    private val scrollStep: Float,
    private val doubleTapMs: Long,
    private val openKeyboard: () -> Unit,
    private val pointer: (x: Int, y: Int, buttons: Int) -> Unit,
) {
    private enum class Gesture { None, Pending, Held, Move, Drag, Scroll }

    var mode = TouchMode.Touch
        set(value) { cancel(); field = value }

    /** Lage des Bildes: Vergrößerung, Verschiebung und Größe des Desktops. */
    var zoom = 1f
    var offsetY = 0f
    var width = 1
    var height = 1

    val x get() = cursorX.toInt()
    val y get() = cursorY.toInt()
    /** Wartet die Berührung noch darauf, ob sie ein langes Drücken wird? */
    val pending get() = gesture == Gesture.Pending

    private var gesture = Gesture.None
    private var cursorX = 0f
    private var cursorY = 0f
    private var startX = 0f
    private var startY = 0f
    private var previousX = 0f
    private var previousY = 0f
    private var scrollY = 0f
    private var lastTapTime = Long.MIN_VALUE / 2
    private var secondTap = false

    /** Setzt den Zeiger an eine Stelle des Bildschirms. */
    fun moveTo(viewX: Float, viewY: Float, buttons: Int = 0) =
        place(viewX / zoom, (viewY + offsetY) / zoom, buttons)

    fun center() = place(width / 2f, height / 2f, 0)

    /** Bewegt den Zeiger um Mausbewegungen in Desktop-Punkten, etwa von einer eingefangenen Maus. */
    fun moveBy(dx: Float, dy: Float, buttons: Int = 0) = place(cursorX + dx, cursorY + dy, buttons)

    private fun place(newX: Float, newY: Float, buttons: Int) {
        cursorX = newX.coerceIn(0f, (width - 1).toFloat())
        cursorY = newY.coerceIn(0f, (height - 1).toFloat())
        pointer(x, y, buttons)
    }

    fun click(button: Int) {
        pointer(x, y, button)
        pointer(x, y, 0)
    }

    fun down(x: Float, y: Float, time: Long) {
        cancel()
        secondTap = time - lastTapTime <= doubleTapMs
        gesture = Gesture.Pending
        startX = x
        startY = y
    }

    /** Ein zweiter Finger scrollt in beiden Modi. */
    fun secondFinger(x: Float, y: Float) {
        cancel()
        startScroll(x, y)
    }

    private fun startScroll(x: Float, y: Float) {
        gesture = Gesture.Scroll
        scrollY = y
        if (mode == TouchMode.Touch) moveTo(x, y) // das Mausrad trifft das Fenster unter dem Zeiger
    }

    /** Lange gedrückt: Loslassen wird ein Rechtsklick, Ziehen hält die linke Taste. */
    fun longPress(): Boolean {
        if (!pending) return false
        gesture = Gesture.Held
        return true
    }

    fun move(x: Float, y: Float) {
        val moved = hypot(x - startX, y - startY) > slop
        if (gesture == Gesture.Pending && moved) {
            if (mode == TouchMode.Touch) {
                startScroll(startX, startY)
            } else {
                gesture = Gesture.Move
                previousX = x // ohne Sprung um die Toleranz
                previousY = y
            }
        } else if (gesture == Gesture.Held && moved) {
            gesture = Gesture.Drag
            previousX = startX
            previousY = startY
            if (mode == TouchMode.Touch) moveTo(startX, startY)
            pointer(this.x, this.y, LEFT)
        }
        when (gesture) {
            Gesture.Move -> follow(x, y, 0)
            Gesture.Drag -> if (mode == TouchMode.Touch) moveTo(x, y, LEFT) else follow(x, y, LEFT)
            Gesture.Scroll -> while (abs(y - scrollY) >= scrollStep) {
                val down = y > scrollY
                click(if (down) WHEEL_UP else WHEEL_DOWN)
                scrollY += if (down) scrollStep else -scrollStep
            }
            else -> Unit
        }
    }

    private fun follow(x: Float, y: Float, buttons: Int) {
        val scale = TRACKPAD_SPEED / zoom
        place(cursorX + (x - previousX) * scale, cursorY + (y - previousY) * scale, buttons)
        previousX = x
        previousY = y
    }

    fun up(time: Long) {
        when (gesture) {
            Gesture.Pending -> tap(time)
            Gesture.Held -> {
                if (mode == TouchMode.Touch) moveTo(startX, startY)
                click(RIGHT)
            }
            else -> Unit
        }
        cancel()
    }

    private fun tap(time: Long) {
        if (mode == TouchMode.Touch) {
            // Beim Doppeltippen trifft der Finger nie genau dieselbe Stelle, X11 verlangt das aber.
            val near = hypot(startX - cursorX * zoom, startY + offsetY - cursorY * zoom) < slop * 3
            if (!near || !secondTap) moveTo(startX, startY)
        }
        lastTapTime = time
        click(LEFT)
        if (secondTap && mode == TouchMode.Trackpad) openKeyboard()
    }

    fun cancel() {
        if (gesture == Gesture.Drag) pointer(x, y, 0)
        gesture = Gesture.None
    }

    companion object {
        const val LEFT = 1
        const val MIDDLE = 2
        const val RIGHT = 4
        const val WHEEL_UP = 8
        const val WHEEL_DOWN = 16
        private const val TRACKPAD_SPEED = 1.5f
    }
}
