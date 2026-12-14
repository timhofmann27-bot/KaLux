package de.kalipocket.app.vault

import java.io.File
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.IOException

/**
 * Der Tresor auf der Platte.
 *
 * - [storage] liegt außerhalb von Kali (App-Speicher) und enthält Schlüsseldatei
 *   und verschlüsselten Inhalt. Eine Neuinstallation von Kali lässt ihn stehen.
 * - [plainDir] ist der Ordner in Kali (/root/Tresor). Er existiert nur, solange
 *   der Tresor offen ist.
 *
 * Verschließen braucht keine PIN, darum kann der Sicherheitsknopf oder ein
 * Neustart der App den Tresor jederzeit zumachen. Nicht thread-sicher: Aufrufer
 * sorgt für einen Aufruf zur Zeit.
 */
class VaultStore(
    private val storage: File,
    val plainDir: File,
    private val crypto: VaultCrypto,
) {
    private val keyFile = File(storage, "key.bin")
    private val dataFile = File(storage, "data.bin")

    val isSetUp: Boolean get() = keyFile.exists()
    val isOpen: Boolean get() = isSetUp && plainDir.exists()

    /** Legt den Tresor mit [pin] an und öffnet ihn (leerer Ordner oder vorhandene Dateien). */
    fun setUp(pin: CharArray) {
        check(!isSetUp) { "Tresor existiert schon" }
        storage.mkdirs()
        writeAtomically(keyFile) { it.write(crypto.newKeys(pin).encode()) }
        plainDir.mkdirs()
    }

    /** Wirft [WrongPinException] oder [VaultBrokenException]. */
    fun open(pin: CharArray) {
        if (isOpen) return
        val privateKey = crypto.unlock(keys(), pin)
        if (!dataFile.exists()) { plainDir.mkdirs(); return }
        val partial = File(plainDir.parentFile, ".${plainDir.name}.entpacken")
        VaultArchive.deleteTree(partial)
        try {
            dataFile.inputStream().buffered().use { input ->
                VaultArchive.unpack(crypto.decryptingStream(privateKey, input), partial)
            }
            if (!partial.renameTo(plainDir)) throw IOException("Tresor-Ordner ließ sich nicht anlegen")
        } catch (e: Exception) {
            VaultArchive.deleteTree(partial)
            throw e
        }
    }

    /** Verschlüsselt den Ordner und löscht danach den Klartext. Gibt die Zahl der Dateien zurück. */
    fun close(): Int {
        if (!isOpen) return 0
        val keys = keys()
        var count = 0
        writeAtomically(dataFile) { out ->
            // Der Verschlüsselungsstrom schließt beim Beenden seinen Zielstrom. Die
            // Datei muss danach aber noch auf die Platte geschrieben werden.
            val keepOpen = object : FilterOutputStream(out) {
                override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
                override fun close() = flush()
            }
            crypto.encryptingStream(keys, keepOpen).use { count = VaultArchive.pack(plainDir, it) }
        }
        VaultArchive.deleteTree(plainDir)
        return count
    }

    fun changePin(oldPin: CharArray, newPin: CharArray) {
        val updated = crypto.changePin(keys(), oldPin, newPin)
        writeAtomically(keyFile) { it.write(updated.encode()) }
    }

    /** Löscht Tresor und Inhalt endgültig, z. B. bei vergessener PIN. */
    fun reset() {
        VaultArchive.deleteTree(plainDir)
        VaultArchive.deleteTree(storage)
    }

    private fun keys() = VaultKeys.decode(keyFile.readBytes())

    /** Erst in eine Nebendatei schreiben, auf die Platte bringen, dann umbenennen. */
    private fun writeAtomically(target: File, write: (FileOutputStream) -> Unit) {
        val temp = File(target.parentFile, target.name + ".neu")
        try {
            FileOutputStream(temp).use { out ->
                write(out)
                out.flush()
                out.fd.sync()
            }
            if (!temp.renameTo(target)) throw IOException("${target.name} ließ sich nicht ersetzen")
        } finally {
            temp.delete()
        }
    }
}
