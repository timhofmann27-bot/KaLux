package de.kalipocket.app.browser

import java.net.URI

/**
 * Macht aus dem, was in der Adresszeile steht, eine Adresse oder eine Suche.
 *
 * Auf lokale Dienste ausgelegt: `localhost:8080`, `127.0.0.1`, Tailscale-Adressen
 * (`100.x.y.z`, `rechner.tailnet.ts.net`) und Kurznamen mit Port (`nexxo-home:8080`)
 * werden direkt geöffnet, und zwar per http, weil lokale Web-Oberflächen selten
 * ein Zertifikat haben. Normale Domains bekommen https.
 */
object AddressInput {
    private val schemeRe = Regex("^https?://", RegexOption.IGNORE_CASE)
    private val ipv4Re = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")
    private val labelRe = Regex("^[a-z0-9]([a-z0-9-]*[a-z0-9])?$")
    private val localSuffixes = listOf(".localhost", ".local", ".lan", ".home.arpa", ".internal", ".ts.net")

    /** Leerer Text ergibt "". */
    fun resolve(raw: String, engine: SearchEngine): String {
        val text = raw.trim()
        if (text.isEmpty()) return ""
        if (text.any { it.isWhitespace() }) return engine.searchUrl(text)
        if (schemeRe.containsMatchIn(text)) return text
        if (text.equals("about:blank", ignoreCase = true)) return "about:blank"

        val cut = text.indexOfFirst { it == '/' || it == '?' || it == '#' }
        val authority = if (cut < 0) text else text.substring(0, cut)
        val (host, port) = splitHostPort(authority) ?: return engine.searchUrl(text)
        val h = host.lowercase()
        val isAddress = when {
            port != null -> isIpv4(h) || isIpv6(h) || isHostName(h)
            else -> h == "localhost" || isIpv4(h) || isIpv6(h) || (h.contains('.') && isHostName(h) && hasTld(h))
        }
        if (!isAddress) return engine.searchUrl(text)
        // Tailscale Serve läuft per https auf Port 443, eigene Dienste mit Port per http.
        val plain = isLocal(h) && !(h.endsWith(".ts.net") && port == null)
        return (if (plain) "http://" else "https://") + text
    }

    /** Lokales Netz, eigenes Gerät oder Tailscale. */
    fun isLocal(host: String): Boolean {
        val h = host.lowercase().removeSuffix(".")
        if (h == "localhost" || isIpv4(h) || isIpv6(h)) return true
        if (localSuffixes.any { h.endsWith(it) }) return true
        return !h.contains('.')
    }

    /** Kurzform für die Adresszeile: ohne https://, ohne www. und ohne Schrägstrich am Ende. */
    fun display(url: String): String {
        if (url.isEmpty()) return ""
        val noScheme = url.replaceFirst(Regex("^https://", RegexOption.IGNORE_CASE), "")
        return noScheme.removePrefix("www.").removeSuffix("/")
    }

    /** Rechnername einer Adresse, für Zertifikats-Ausnahmen und die Tab-Liste. */
    fun host(url: String): String = runCatching { URI(url).host }.getOrNull().orEmpty()

    private fun splitHostPort(authority: String): Pair<String, Int?>? {
        if (authority.isEmpty() || authority.contains('@')) return null
        if (authority.startsWith('[')) {
            val end = authority.indexOf(']')
            if (end < 0) return null
            val rest = authority.substring(end + 1)
            val port = when {
                rest.isEmpty() -> null
                rest.startsWith(':') -> parsePort(rest.substring(1)) ?: return null
                else -> return null
            }
            return authority.substring(0, end + 1) to port
        }
        return when (authority.count { it == ':' }) {
            0 -> authority to null
            1 -> {
                val (h, p) = authority.split(':')
                if (h.isEmpty()) null else h to (parsePort(p) ?: return null)
            }
            else -> null
        }
    }

    private fun parsePort(text: String): Int? =
        text.takeIf { it.isNotEmpty() && it.length <= 5 && it.all(Char::isDigit) }?.toInt()?.takeIf { it in 1..65535 }

    private fun isIpv4(h: String): Boolean =
        ipv4Re.matchEntire(h)?.groupValues?.drop(1)?.all { it.toInt() <= 255 } == true

    private fun isIpv6(h: String): Boolean =
        h.length > 2 && h.startsWith('[') && h.endsWith(']') &&
            h.substring(1, h.length - 1).let { inner -> inner.contains(':') && inner.all { it.isLetterOrDigit() || it == ':' || it == '.' || it == '%' } }

    private fun isHostName(h: String): Boolean =
        h.length <= 253 && h.split('.').all { it.length <= 63 && labelRe.matches(it) }

    private fun hasTld(h: String): Boolean = h.substringAfterLast('.').let { tld ->
        tld.length >= 2 && (tld.all { it in 'a'..'z' } || tld.startsWith("xn--"))
    }
}
