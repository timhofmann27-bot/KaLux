package de.kalipocket.app.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserTest {
    private fun go(text: String) = AddressInput.resolve(text, SearchEngine.DuckDuckGo)
    private fun search(text: String) = SearchEngine.DuckDuckGo.searchUrl(text)

    @Test fun `normale Domains bekommen https`() {
        assertEquals("https://example.com", go("example.com"))
        assertEquals("https://kali.org/docs", go(" kali.org/docs "))
        assertEquals("http://Example.com", go("http://Example.com"))
    }

    @Test fun `lokale Dienste per http`() {
        assertEquals("http://localhost:8080", go("localhost:8080"))
        assertEquals("http://localhost", go("localhost"))
        assertEquals("http://127.0.0.1:3000/x", go("127.0.0.1:3000/x"))
        assertEquals("http://192.168.1.1", go("192.168.1.1"))
        assertEquals("http://[::1]:8080", go("[::1]:8080"))
        assertEquals("http://router.local", go("router.local"))
    }

    @Test fun `Tailscale-Adressen`() {
        assertEquals("http://100.101.1.2", go("100.101.1.2"))
        assertEquals("http://nexxo-home:8080", go("nexxo-home:8080"))
        assertEquals("https://pc.tail1234.ts.net", go("pc.tail1234.ts.net"))
        assertEquals("http://pc.tail1234.ts.net:8080", go("pc.tail1234.ts.net:8080"))
    }

    @Test fun `alles andere wird gesucht`() {
        assertEquals(search("nmap ports scannen"), go("nmap ports scannen"))
        assertEquals(search("nexxo-home"), go("nexxo-home"))
        assertEquals(search("javascript:alert(1)"), go("javascript:alert(1)"))
        assertEquals(search("1.2"), go("1.2"))
        assertEquals(search("999.1.1.1"), go("999.1.1.1"))
        assertEquals("", go("   "))
    }

    @Test fun `Suche wird kodiert`() {
        assertEquals("https://duckduckgo.com/?q=a+%26+b", search("a & b"))
        assertEquals(SearchEngine.DuckDuckGo, SearchEngine.fromId(null))
        assertEquals(SearchEngine.Mojeek, SearchEngine.fromId("mojeek"))
    }

    @Test fun `lokal oder nicht`() {
        assertTrue(AddressInput.isLocal("nexxo-home"))
        assertTrue(AddressInput.isLocal("100.64.0.1"))
        assertFalse(AddressInput.isLocal("example.com"))
    }

    @Test fun `Anzeige in der Adresszeile`() {
        assertEquals("kali.org/docs", AddressInput.display("https://www.kali.org/docs/"))
        assertEquals("http://localhost:8080", AddressInput.display("http://localhost:8080/"))
        assertEquals("localhost", AddressInput.host("http://localhost:8080/x"))
    }

    @Test fun `Verlauf ohne Doppelte und begrenzt`() {
        var list = emptyList<Visit>()
        list = BrowserLists.addVisit(list, Visit("A", "a", 1))
        list = BrowserLists.addVisit(list, Visit("B", "b", 2))
        list = BrowserLists.addVisit(list, Visit("A2", "a", 3))
        assertEquals(listOf("a", "b"), list.map { it.url })
        assertEquals("A2", list.first().title)
        assertEquals(2, BrowserLists.addVisit(list, Visit("C", "c", 4), max = 2).size)
    }

    @Test fun `Lesezeichen umschalten`() {
        val one = BrowserLists.toggleBookmark(emptyList(), Bookmark("A", "a"))
        assertEquals(1, one.size)
        assertTrue(BrowserLists.toggleBookmark(one, Bookmark("A", "a")).isEmpty())
    }
}

class LocalServicesTest {
    @Test fun `nur Web-Dienste mit passendem Schema`() {
        val found = LocalServices.from(
            listOf(22, 8080, 8834, 5432, 1234).map { de.kalipocket.app.status.OpenPort(it, emptyList()) },
        )
        assertEquals(listOf(8080, 8834, 1234), found.map { it.port })
        assertEquals("http://127.0.0.1:8080", found[0].url)
        assertEquals("https://127.0.0.1:8834", found[1].url)
        assertEquals("Dienst", found[2].label)
    }
}
