package de.kalipocket.app.launcher

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Ein Eintrag in der Seitenleiste: eine Kali-Funktion oder eine Android-App. */
sealed interface Pin {
    val key: String

    data class Kali(val function: KaliFunction) : Pin {
        override val key get() = "kali:${function.name}"
    }

    data class App(val component: ComponentName) : Pin {
        override val key get() = "app:${component.flattenToString()}"
    }

    companion object {
        fun parse(key: String): Pin? = when {
            key.startsWith("kali:") ->
                KaliFunction.entries.firstOrNull { it.name == key.removePrefix("kali:") }?.let(::Kali)
            key.startsWith("app:") ->
                ComponentName.unflattenFromString(key.removePrefix("app:"))?.let(::App)
            else -> null
        }
    }
}

/** Kali-Funktionen, die man anheften kann. */
enum class KaliFunction(val label: String) {
    Terminal("Terminal"),
    Desktop("Desktop"),
    Tools("Tool-Hilfe"),
}

/** Angeheftete Einträge der Seitenleiste, in ihrer Reihenfolge gespeichert. */
class PinStore(context: Context) {
    private val prefs = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    var pins by mutableStateOf(load())
        private set

    fun isPinned(pin: Pin) = pins.any { it.key == pin.key }

    fun toggle(pin: Pin) = save(if (isPinned(pin)) pins.filter { it.key != pin.key } else pins + pin)

    fun unpin(pin: Pin) = save(pins.filter { it.key != pin.key })

    /** Entfernt Apps, die es nicht mehr gibt. */
    fun dropMissing(installed: Set<ComponentName>) {
        val kept = pins.filter { it !is Pin.App || it.component in installed }
        if (kept.size != pins.size) save(kept)
    }

    private fun load(): List<Pin> {
        val raw = prefs.getString(KEY, null) ?: return DEFAULT
        return raw.split('\n').filter { it.isNotBlank() }.mapNotNull(Pin::parse)
    }

    private fun save(list: List<Pin>) {
        pins = list
        prefs.edit().putString(KEY, list.joinToString("\n") { it.key }).apply()
    }

    private companion object {
        const val KEY = "pins"
        val DEFAULT = listOf(KaliFunction.Terminal, KaliFunction.Desktop, KaliFunction.Tools).map(Pin::Kali)
    }
}
