package de.kalipocket.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import de.kalipocket.app.KaliApp
import de.kalipocket.app.MainActivity
import de.kalipocket.app.R

/**
 * Vordergrund-Dienst mit dauerhafter Benachrichtigung. Er läuft nur, solange
 * Terminals oder der Desktop offen sind oder Kali installiert wird, und verhindert, dass Android
 * die App im Hintergrund einfriert.
 */
class KaliService : Service() {
    private val app get() = application as KaliApp
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Laufende Terminals", NotificationManager.IMPORTANCE_LOW)
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Muss auf jeden Start folgen, sonst beendet Android die App.
        startForeground(NOTIFICATION_ID, notification())
        if (intent?.action == ACTION_CLOSE_ALL) {
            app.desktop.stop()
            app.terminals.closeAll()
        }
        refresh()
        return START_NOT_STICKY
    }

    private fun refresh() {
        if (!app.hasWork) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification())
        updateWakeLock(app.keepCpuAwake || app.installing)
    }

    // Ohne Zeitlimit: Scans dürfen Stunden dauern. Freigabe in onDestroy().
    @android.annotation.SuppressLint("WakelockTimeout")
    private fun updateWakeLock(wanted: Boolean) {
        if (wanted && wakeLock == null) {
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "KaliPocket:work")
                .apply { acquire() }
        } else if (!wanted) {
            wakeLock?.release()
            wakeLock = null
        }
    }

    private fun notification(): Notification {
        val running = app.terminals.runningCount
        val text = when {
            app.installing -> "Kali wird installiert"
            running == 0 -> "Desktop läuft"
            else -> (if (running == 1) "1 Terminal" else "$running Terminals") +
                (if (app.desktop.isActive) " und Desktop laufen" else if (running == 1) " läuft" else " laufen")
        }
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), flags)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("KaliPocket")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .apply {
                if (running > 0 || app.desktop.isActive) {
                    val close = Intent(this@KaliService, KaliService::class.java).setAction(ACTION_CLOSE_ALL)
                    addAction(0, "Alles beenden", PendingIntent.getService(this@KaliService, 1, close, flags))
                }
            }
            .build()
    }

    override fun onDestroy() {
        updateWakeLock(false)
        instance = null
        super.onDestroy()
        // Kam zwischen stopSelf() und hier neue Arbeit dazu, neu starten.
        update(app)
    }

    companion object {
        private const val CHANNEL = "running"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_CLOSE_ALL = "de.kalipocket.app.CLOSE_ALL"

        private var instance: KaliService? = null

        /** Startet, aktualisiert oder beendet den Dienst passend zu [KaliApp.hasWork]. */
        fun update(app: KaliApp) {
            val running = instance
            when {
                running != null -> running.refresh()
                app.hasWork -> try {
                    ContextCompat.startForegroundService(app, Intent(app, KaliService::class.java))
                } catch (e: IllegalStateException) {
                    Log.w("KaliPocket", "Dienst ließ sich nicht starten", e)
                }
            }
        }
    }
}
