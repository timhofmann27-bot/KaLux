package de.kalipocket.app.browser

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

data class Bookmark(val title: String, val url: String)
data class Visit(val title: String, val url: String, val time: Long)

/** Reine Listenlogik, getrennt vom Speichern, damit sie testbar ist. */
object BrowserLists {
    const val MAX_HISTORY = 300

    /** Neuer Besuch nach oben, ältere Einträge derselben Adresse fallen weg. */
    fun addVisit(list: List<Visit>, visit: Visit, max: Int = MAX_HISTORY): List<Visit> =
        (listOf(visit) + list.filter { it.url != visit.url }).take(max)

    fun toggleBookmark(list: List<Bookmark>, bookmark: Bookmark): List<Bookmark> =
        if (list.any { it.url == bookmark.url }) list.filter { it.url != bookmark.url } else list + bookmark
}

/**
 * Lesezeichen, Verlauf und Einstellungen des Browsers. Alles bleibt auf dem
 * Handy (SharedPreferences „browser“), nichts wird synchronisiert.
 *
 * Standards nach Tims Wunsch datensparsam: Drittanbieter-Cookies aus,
 * Safe Browsing (fragt Google) aus, Suche per DuckDuckGo.
 */
class BrowserStore(context: Context) {
    private val prefs = context.getSharedPreferences("browser", Context.MODE_PRIVATE)

    var bookmarks by mutableStateOf(readBookmarks())
        private set
    var history by mutableStateOf(readHistory())
        private set

    var engine: SearchEngine
        get() = engineState.value
        set(value) { engineState.value = value; prefs.edit().putString("engine", value.id).apply() }
    private val engineState = mutableStateOf(SearchEngine.fromId(prefs.getString("engine", null)))

    var saveHistory by BoolPref("saveHistory", true)
    var javaScript by BoolPref("javaScript", true)
    var thirdPartyCookies by BoolPref("thirdPartyCookies", false)
    var safeBrowsing by BoolPref("safeBrowsing", false)

    fun isBookmarked(url: String) = bookmarks.any { it.url == url }

    fun toggleBookmark(title: String, url: String) {
        bookmarks = BrowserLists.toggleBookmark(bookmarks, Bookmark(title.ifBlank { url }, url))
        writeBookmarks()
    }

    fun removeBookmark(url: String) {
        bookmarks = bookmarks.filter { it.url != url }
        writeBookmarks()
    }

    fun recordVisit(title: String, url: String) {
        if (!saveHistory) return
        if (!url.startsWith("http://") && !url.startsWith("https://")) return
        history = BrowserLists.addVisit(history, Visit(title.ifBlank { url }, url, System.currentTimeMillis()))
        writeHistory()
    }

    fun removeVisit(url: String) {
        history = history.filter { it.url != url }
        writeHistory()
    }

    fun clearHistory() {
        history = emptyList()
        writeHistory()
    }

    private fun writeBookmarks() {
        val array = JSONArray()
        bookmarks.forEach { array.put(JSONObject().put("t", it.title).put("u", it.url)) }
        prefs.edit().putString("bookmarks", array.toString()).apply()
    }

    private fun writeHistory() {
        val array = JSONArray()
        history.forEach { array.put(JSONObject().put("t", it.title).put("u", it.url).put("w", it.time)) }
        prefs.edit().putString("history", array.toString()).apply()
    }

    private fun readBookmarks(): List<Bookmark> = readArray("bookmarks") { Bookmark(it.getString("t"), it.getString("u")) }
    private fun readHistory(): List<Visit> = readArray("history") { Visit(it.getString("t"), it.getString("u"), it.getLong("w")) }

    private fun <T> readArray(key: String, map: (JSONObject) -> T): List<T> = runCatching {
        val array = JSONArray(prefs.getString(key, null) ?: return emptyList())
        (0 until array.length()).map { map(array.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    private inner class BoolPref(private val key: String, default: Boolean) : ReadWriteProperty<Any?, Boolean> {
        private val state = mutableStateOf(prefs.getBoolean(key, default))
        override fun getValue(thisRef: Any?, property: KProperty<*>) = state.value
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) {
            state.value = value
            prefs.edit().putBoolean(key, value).apply()
        }
    }
}
