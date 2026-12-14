package de.kalipocket.app.vault

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import de.kalipocket.app.kali.KaliEnvironment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

enum class VaultState { NotSetUp, Locked, Open }

sealed interface OpenResult {
    data object Opened : OpenResult
    /** [waitMillis] > 0: Nach zu vielen Fehlversuchen ist eine Pause nötig. */
    data class WrongPin(val waitMillis: Long) : OpenResult
    data class MustWait(val waitMillis: Long) : OpenResult
    data class Failed(val message: String) : OpenResult
}

/**
 * Der Tresor-Ordner /root/Tresor in Kali. Lebt in der Application.
 *
 * Er schließt sich von selbst, wenn KaliPocket [AUTO_CLOSE_MINUTES] Minuten im
 * Hintergrund war, und ist nach jedem Neustart der App zu.
 */
class VaultManager(context: Context, env: KaliEnvironment) {
    private val protector = KeystoreProtector()
    private val store = VaultStore(
        storage = File(context.filesDir, "vault"),
        plainDir = File(env.rootfs, "root/Tresor"),
        crypto = VaultCrypto(protector),
    )
    private val prefs = context.getSharedPreferences("vault", Context.MODE_PRIVATE)
    private val throttle = PinThrottle(object : ThrottleStore {
        override var failures: Int
            get() = prefs.getInt("failures", 0)
            set(value) { prefs.edit().putInt("failures", value).apply() }
        override var lockedUntil: Long
            get() = prefs.getLong("lockedUntil", 0)
            set(value) { prefs.edit().putLong("lockedUntil", value).apply() }
    })

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val mutex = Mutex()
    private var autoClose: Job? = null

    var state by mutableStateOf(currentState())
        private set
    /** Läuft gerade Öffnen oder Verschließen? */
    var busy by mutableStateOf(false)
        private set

    /** Pfad, unter dem Kali den offenen Tresor sieht. */
    val kaliPath = "/root/Tresor"

    init {
        // Ein beim letzten Mal offen gebliebener Tresor (App wurde beendet) wird sofort verschlossen.
        if (store.isOpen) scope.launch { close() }
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) {
                autoClose?.cancel()
                autoClose = scope.launch {
                    delay(AUTO_CLOSE_MINUTES * 60_000L)
                    close()
                }
            }

            override fun onStart(owner: LifecycleOwner) {
                autoClose?.cancel()
            }
        })
    }

    fun waitMillis(): Long = throttle.waitMillis()

    suspend fun setUp(pin: CharArray): Result<Unit> = work { store.setUp(pin) }

    suspend fun open(pin: CharArray): OpenResult {
        throttle.waitMillis().takeIf { it > 0 }?.let { return OpenResult.MustWait(it) }
        var result: OpenResult = OpenResult.Opened
        work {
            try {
                store.open(pin)
                throttle.onSuccess()
            } catch (_: WrongPinException) {
                throttle.onFailure()
                result = OpenResult.WrongPin(throttle.waitMillis())
            }
        }.onFailure { result = OpenResult.Failed(it.message ?: it.javaClass.simpleName) }
        return result
    }

    /** Verschließt den Tresor. Braucht keine PIN. Gibt die Zahl der gesicherten Dateien zurück. */
    suspend fun close(): Result<Int> {
        autoClose?.cancel()
        var count = 0
        return work { count = store.close() }.map { count }
    }

    suspend fun changePin(oldPin: CharArray, newPin: CharArray): Result<Unit> = work { store.changePin(oldPin, newPin) }

    /** Löscht Tresor und Inhalt unwiderruflich. */
    suspend fun reset(): Result<Unit> = work {
        store.reset()
        runCatching { protector.delete() }
        throttle.onSuccess()
    }

    private suspend fun work(block: () -> Unit): Result<Unit> = mutex.withLock {
        withContext(Dispatchers.Main) { busy = true }
        try {
            withContext(Dispatchers.IO) { runCatching(block) }
        } finally {
            withContext(Dispatchers.Main) {
                busy = false
                state = currentState()
            }
        }
    }

    private fun currentState() = when {
        !store.isSetUp -> VaultState.NotSetUp
        store.isOpen -> VaultState.Open
        else -> VaultState.Locked
    }

    companion object {
        const val AUTO_CLOSE_MINUTES = 10
    }
}
