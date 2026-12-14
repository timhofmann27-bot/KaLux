package de.kalipocket.app.browser

import java.net.URLEncoder

/**
 * Suchmaschinen für die Adresszeile. Alle ohne Konto und ohne Werbeprofil.
 * Standard ist DuckDuckGo, die anderen stehen unter „Erweitert“.
 */
enum class SearchEngine(val id: String, val label: String, val hint: String, private val base: String) {
    DuckDuckGo("ddg", "DuckDuckGo", "Standard, speichert keine Suchen", "https://duckduckgo.com/?q="),
    Startpage("startpage", "Startpage", "Google-Ergebnisse ohne Profil", "https://www.startpage.com/sp/search?query="),
    Brave("brave", "Brave Search", "Eigener Suchindex", "https://search.brave.com/search?q="),
    Mojeek("mojeek", "Mojeek", "Eigener Suchindex, ohne Tracking", "https://www.mojeek.com/search?q=");

    fun searchUrl(query: String): String = base + URLEncoder.encode(query, "UTF-8")

    companion object {
        fun fromId(id: String?): SearchEngine = entries.firstOrNull { it.id == id } ?: DuckDuckGo
    }
}
