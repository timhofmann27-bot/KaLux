package de.kalipocket.app.launcher

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Sieben feste Schnellstart-Felder in der Seitenleiste. Ab Werk leer.
 * Jedes Feld hält höchstens eine Android-App.
 */
class SlotStore(context: Context) {
    private val prefs = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)

    var slots by mutableStateOf(load())
        private set

    operator fun get(index: Int): ComponentName? = slots.getOrNull(index)

    fun set(index: Int, component: ComponentName?) {
        if (index !in 0 until COUNT) return
        save(slots.toMutableList().also { it[index] = component })
    }

    /** Erstes leeres Feld, oder null, wenn alle belegt sind. */
    fun firstEmpty(): Int? = slots.indexOfFirst { it == null }.takeIf { it >= 0 }

    /** Leert Felder, deren App es nicht mehr gibt. */
    fun dropMissing(installed: Set<ComponentName>) {
        val kept = slots.map { it?.takeIf { c -> c in installed } }
        if (kept != slots) save(kept)
    }

    private fun load(): List<ComponentName?> {
        val raw = prefs.getString(KEY, null)?.split('\n').orEmpty()
        return List(COUNT) { i -> raw.getOrNull(i)?.takeIf { it.isNotBlank() }?.let(ComponentName::unflattenFromString) }
    }

    private fun save(list: List<ComponentName?>) {
        slots = list
        prefs.edit().putString(KEY, list.joinToString("\n") { it?.flattenToString().orEmpty() }).apply()
    }

    companion object {
        const val COUNT = 7
        private const val KEY = "slots"
    }
}
