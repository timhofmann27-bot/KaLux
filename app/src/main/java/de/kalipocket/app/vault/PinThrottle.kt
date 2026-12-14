package de.kalipocket.app.vault

/** Wo der Zähler für falsche PINs liegt. Auf dem Handy in den SharedPreferences. */
interface ThrottleStore {
    var failures: Int
    var lockedUntil: Long
}

/**
 * Bremst das Durchprobieren von PINs: Die ersten [FREE_ATTEMPTS] Fehlversuche
 * sind frei, danach wächst die Wartezeit von 30 Sekunden bis höchstens 1 Stunde.
 */
class PinThrottle(private val store: ThrottleStore, private val clock: () -> Long = System::currentTimeMillis) {

    /** Millisekunden, bis die nächste Eingabe erlaubt ist. 0 = sofort. */
    fun waitMillis(): Long = (store.lockedUntil - clock()).coerceAtLeast(0)

    fun onFailure() {
        val failures = store.failures + 1
        store.failures = failures
        if (failures >= FREE_ATTEMPTS) store.lockedUntil = clock() + delayFor(failures)
    }

    fun onSuccess() {
        store.failures = 0
        store.lockedUntil = 0
    }

    companion object {
        const val FREE_ATTEMPTS = 5
        private const val FIRST_DELAY = 30_000L
        private const val MAX_DELAY = 60 * 60_000L

        fun delayFor(failures: Int): Long {
            if (failures < FREE_ATTEMPTS) return 0
            val doublings = (failures - FREE_ATTEMPTS).coerceAtMost(20)
            return (FIRST_DELAY shl doublings).coerceAtMost(MAX_DELAY)
        }
    }
}

/** Nur Ziffern, mindestens 6. Kürzere PINs wären selbst mit Wartezeiten schnell durchprobiert. */
object PinRules {
    const val MIN_LENGTH = 6
    const val MAX_LENGTH = 16

    fun isValid(pin: CharSequence) = pin.length in MIN_LENGTH..MAX_LENGTH && pin.all { it in '0'..'9' }
}
