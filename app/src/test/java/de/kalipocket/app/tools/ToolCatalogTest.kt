package de.kalipocket.app.tools

import org.junit.Assert.assertEquals
import org.junit.Test

class ToolCatalogTest {
    @Test fun `nur fertig installierte Pakete zählen`() {
        val status = """
            Package: nmap
            Status: install ok installed

            Package: hydra
            Status: deinstall ok config-files

            Package: john
            Status: install ok unpacked
        """.trimIndent()
        assertEquals(setOf("nmap"), parseInstalledPackages(status.lineSequence()))
    }

    @Test fun `Ziel wird eingesetzt und enthält keine Steuerzeichen`() {
        val example = ToolExample("", "nmap ZIEL")
        assertEquals("nmap ZIEL", example.commandFor("  "))
        assertEquals("nmap 10.0.0.1", example.commandFor(" 10.0.0.1\r\n"))
    }

    @Test fun `Sammlungen laufen ohne Rückfragen durch`() {
        assertEquals(
            "apt update && DEBIAN_FRONTEND=noninteractive apt install -y kali-linux-default",
            ToolBundle.Standard.installCommand,
        )
    }

    @Test fun `Toolnamen sind eindeutig`() {
        assertEquals(ToolCatalog.tools.size, ToolCatalog.tools.map { it.name }.toSet().size)
    }
}
