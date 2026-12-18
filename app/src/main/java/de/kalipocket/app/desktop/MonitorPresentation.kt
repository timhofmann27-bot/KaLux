package de.kalipocket.app.desktop

import android.app.Presentation
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Display
import android.view.View
import android.view.WindowManager
import kotlin.math.roundToInt

/**
 * Zeigt den Desktop auf einem externen Monitor (USB-C oder kabellos) in dessen voller Größe.
 * Das Handy bleibt dabei Trackpad und Tastatur.
 */
class MonitorPresentation(context: Context, display: Display, private val desktop: DesktopManager) :
    Presentation(context, display) {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(MonitorView(context, desktop))
    }

    companion object {
        /** Zeigt den Desktop auf [display]. null, wenn der Monitor schon wieder weg ist. */
        fun show(context: Context, display: Display, desktop: DesktopManager): MonitorPresentation? =
            try {
                MonitorPresentation(context, display, desktop).also { it.show() }
            } catch (e: WindowManager.InvalidDisplayException) {
                Log.w("KaliPocket", "Monitor nicht mehr da", e)
                null
            }

        /** Der erste externe Bildschirm, auf dem eine App eigene Inhalte zeigen darf. */
        fun externalDisplay(context: Context): Display? =
            context.getSystemService(DisplayManager::class.java)
                .getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)
                .firstOrNull { it.displayId != Display.DEFAULT_DISPLAY }

        /** Meldet über [onChange], wenn ein Monitor dazukommt oder geht. Rückgabe beendet das Melden. */
        fun watch(context: Context, onChange: (Display?) -> Unit): () -> Unit {
            val manager = context.getSystemService(DisplayManager::class.java)
            val listener = object : DisplayManager.DisplayListener {
                override fun onDisplayAdded(displayId: Int) = onChange(externalDisplay(context))
                override fun onDisplayRemoved(displayId: Int) = onChange(externalDisplay(context))
                override fun onDisplayChanged(displayId: Int) = Unit
            }
            manager.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
            onChange(externalDisplay(context))
            return { manager.unregisterDisplayListener(listener) }
        }
    }
}

/** Das Bild in voller Monitorgröße. Ab Full HD wird hochskaliert, damit Schrift lesbar bleibt. */
private class MonitorView(context: Context, private val desktop: DesktopManager) : View(context) {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val transform = Matrix()
    private val frameCallback: () -> Unit = { postInvalidateOnAnimation() }

    init {
        setBackgroundColor(Color.BLACK)
        keepScreenOn = true
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        desktop.attach(frameCallback)
    }

    override fun onDetachedFromWindow() {
        desktop.detach(frameCallback)
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w == 0 || h == 0) return
        val scale = maxOf(1f, w / FULL_HD)
        desktop.resize((w / scale).roundToInt(), (h / scale).roundToInt())
    }

    override fun onDraw(canvas: Canvas) {
        desktop.withBitmap { bitmap ->
            // Bis der Desktop die neue Größe hat, passt das Bild eingepasst und mittig.
            val scale = minOf(width / bitmap.width.toFloat(), height / bitmap.height.toFloat())
            transform.setScale(scale, scale)
            transform.postTranslate((width - bitmap.width * scale) / 2, (height - bitmap.height * scale) / 2)
            canvas.drawBitmap(bitmap, transform, paint)
        }
    }

    private companion object {
        const val FULL_HD = 1920f
    }
}
