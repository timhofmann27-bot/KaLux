package de.kalipocket.app.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchGesturesTest {
    private val events = mutableListOf<Triple<Int, Int, Int>>()

    private var keyboardOpened = 0

    private fun gestures(touchMode: TouchMode) =
        TouchGestures(slop = 10f, scrollStep = 20f, doubleTapMs = 300, openKeyboard = { keyboardOpened++ }) { x, y, b -> events += Triple(x, y, b) }.apply {
            mode = touchMode
            zoom = 2f
            width = 500
            height = 1000
        }

    private fun buttons() = events.map { it.third }.filter { it != 0 }

    @Test fun `Touch - Wischen dreht das Mausrad ohne Klick`() {
        val g = gestures(TouchMode.Touch)
        g.down(100f, 400f, 5000)
        g.move(100f, 340f)
        g.up(0)
        assertEquals(Triple(50, 200, 0), events.first())
        assertEquals(List(3) { TouchGestures.WHEEL_DOWN }, buttons())
        events.clear()
        g.down(100f, 400f, 5000)
        g.move(100f, 440f)
        g.up(1000)
        assertEquals(List(2) { TouchGestures.WHEEL_UP }, buttons())
    }

    @Test fun `Touch - Tippen klickt unter dem Finger`() {
        val g = gestures(TouchMode.Touch)
        g.offsetY = 20f
        g.down(100f, 400f, 5000)
        g.up(0)
        assertEquals(listOf(Triple(50, 210, 0), Triple(50, 210, 1), Triple(50, 210, 0)), events)
    }

    @Test fun `Trackpad - Wischen bewegt den Zeiger relativ, Tippen klickt dort`() {
        val g = gestures(TouchMode.Trackpad)
        g.center()
        events.clear()
        g.down(10f, 10f, 5000)
        g.move(30f, 10f) // über die Toleranz, noch ohne Sprung
        g.move(70f, 10f) // 40 Punkte * 1,5 / Zoom 2
        g.up(0)
        assertEquals(Triple(280, 500, 0), events.last())
        assertTrue(buttons().isEmpty())
        g.down(900f, 900f, 5000)
        g.up(1000)
        assertEquals(listOf(Triple(280, 500, 1), Triple(280, 500, 0)), events.takeLast(2))
    }

    @Test fun `Trackpad - zwei Finger scrollen, der Zeiger bleibt im Bild`() {
        val g = gestures(TouchMode.Trackpad)
        g.center()
        g.down(100f, 400f, 5000)
        g.secondFinger(100f, 400f)
        g.move(100f, 360f)
        g.up(0)
        assertEquals(List(2) { TouchGestures.WHEEL_DOWN }, buttons())
        assertEquals(250 to 500, g.x to g.y)
        g.down(0f, 0f, 5000)
        g.move(20f, 0f)
        g.move(9000f, 9000f)
        assertEquals(499 to 999, g.x to g.y)
    }

    @Test fun `Langes Drücken ist ein Rechtsklick, mit Ziehen die linke Taste`() {
        for (mode in TouchMode.entries) {
            events.clear()
            val g = gestures(mode)
            g.down(100f, 100f, 5000)
            assertTrue(g.longPress())
            g.up(0)
            assertEquals(listOf(TouchGestures.RIGHT), buttons())
            events.clear()
            g.down(100f, 100f, 5000)
            g.longPress()
            g.move(160f, 100f)
            g.up(1000)
            assertEquals(setOf(TouchGestures.LEFT), buttons().toSet())
            assertEquals(0, events.last().third)
        }
    }

    @Test fun `Nur ein Doppeltipp im Trackpad-Modus öffnet die Tastatur`() {
        fun TouchGestures.tapAt(time: Long) { down(100f, 100f, time); up(time + 50) }
        val touch = gestures(TouchMode.Touch)
        touch.tapAt(1000)
        touch.tapAt(1200)
        val trackpad = gestures(TouchMode.Trackpad)
        trackpad.tapAt(1000)
        trackpad.tapAt(2000)
        assertEquals(0, keyboardOpened)
        trackpad.tapAt(2200)
        assertEquals(1, keyboardOpened)
    }

    @Test fun `Eingefangene Maus bewegt den Zeiger relativ und bleibt im Bild`() {
        val g = gestures(TouchMode.Trackpad)
        g.center()
        g.moveBy(10f, -20f, TouchGestures.LEFT)
        assertEquals(Triple(260, 480, TouchGestures.LEFT), events.last())
        g.moveBy(-10_000f, 10_000f)
        assertEquals(Triple(0, 999, 0), events.last())
    }
}
