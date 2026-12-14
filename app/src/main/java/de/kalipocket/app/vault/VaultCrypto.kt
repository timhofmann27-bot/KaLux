package de.kalipocket.app.vault

import com.google.crypto.tink.HybridDecrypt
import com.google.crypto.tink.HybridEncrypt
import com.google.crypto.tink.InsecureSecretKeyAccess
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.TinkProtoKeysetFormat
import com.google.crypto.tink.hybrid.HybridConfig
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import com.google.crypto.tink.subtle.AesGcmJce
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Die PIN war falsch. */
class WrongPinException : Exception("Falsche PIN")

/** Die Schlüssel lassen sich nicht mehr lesen, z. B. weil der Android-Schlüsselspeicher sie verloren hat. */
class VaultBrokenException(cause: Throwable) : Exception("Tresor-Schlüssel unlesbar", cause)

/**
 * Schützt einen Schlüssel zusätzlich zur PIN. Auf dem Handy ist das ein nicht
 * exportierbarer Schlüssel im Android-Schlüsselspeicher (siehe [KeystoreProtector]).
 * Dadurch lässt sich eine kopierte Tresor-Datei nicht außerhalb des Handys per
 * Durchprobieren aller PINs knacken.
 */
interface KeyProtector {
    fun wrap(plain: ByteArray): ByteArray
    fun unwrap(wrapped: ByteArray): ByteArray
}

/**
 * Schlüsseldatei des Tresors.
 *
 * [publicKeyset] ist der öffentliche Teil eines HPKE-Schlüssels (X25519). Damit
 * lässt sich der Tresor jederzeit ohne PIN verschließen. Der private Teil liegt
 * in [sealedPrivate]: erst mit einem aus der PIN abgeleiteten Schlüssel
 * (PBKDF2) verschlüsselt, dann mit dem [KeyProtector].
 */
class VaultKeys(
    val iterations: Int,
    val salt: ByteArray,
    val publicKeyset: ByteArray,
    val sealedPrivate: ByteArray,
) {
    fun encode(): ByteArray = ByteArrayOutputStream().also { bytes ->
        DataOutputStream(bytes).use { out ->
            out.writeInt(KEY_MAGIC)
            out.writeInt(iterations)
            out.writeBlock(salt)
            out.writeBlock(publicKeyset)
            out.writeBlock(sealedPrivate)
        }
    }.toByteArray()

    companion object {
        private const val KEY_MAGIC = 0x4B504B31 // "KPK1"

        fun decode(data: ByteArray): VaultKeys = DataInputStream(ByteArrayInputStream(data)).use { input ->
            if (input.readInt() != KEY_MAGIC) throw IOException("Keine Tresor-Schlüsseldatei")
            VaultKeys(input.readInt(), input.readBlock(), input.readBlock(), input.readBlock())
        }
    }
}

/**
 * Verschlüsselung des Tresors, nur mit fertigen Bausteinen von Google Tink:
 *
 * - Inhalt: Streaming-AEAD (AES-256-GCM-HKDF, 1-MB-Segmente) mit einem für
 *   jedes Verschließen neuen Schlüssel.
 * - Dieser Schlüssel wird per HPKE (X25519, HKDF-SHA256, AES-256-GCM) an den
 *   öffentlichen Tresor-Schlüssel gebunden und vor den Inhalt geschrieben.
 */
class VaultCrypto(
    private val protector: KeyProtector,
    private val iterations: Int = DEFAULT_ITERATIONS,
) {
    private val random = SecureRandom()

    fun newKeys(pin: CharArray): VaultKeys {
        val private = KeysetHandle.generateNew(KeyTemplates.get(HYBRID_TEMPLATE))
        val publicBytes = TinkProtoKeysetFormat.serializeKeysetWithoutSecret(private.publicKeysetHandle)
        return sealPrivate(private, pin, publicBytes)
    }

    /** Neue PIN. Der Inhalt muss dafür nicht neu verschlüsselt werden. */
    fun changePin(keys: VaultKeys, oldPin: CharArray, newPin: CharArray): VaultKeys =
        sealPrivate(unlock(keys, oldPin), newPin, keys.publicKeyset)

    /** Prüft die PIN und gibt den privaten Schlüssel zurück. */
    fun unlock(keys: VaultKeys, pin: CharArray): KeysetHandle {
        val pinSealed = try {
            protector.unwrap(keys.sealedPrivate)
        } catch (e: GeneralSecurityException) {
            throw VaultBrokenException(e)
        }
        val plain = try {
            AesGcmJce(pinKey(pin, keys.salt, keys.iterations)).decrypt(pinSealed, AAD_KEY)
        } catch (e: GeneralSecurityException) {
            throw WrongPinException()
        }
        return TinkProtoKeysetFormat.parseKeyset(plain, InsecureSecretKeyAccess.get())
    }

    /** Schreibt den Kopf nach [out] und gibt den Strom für den Klartext zurück. Braucht keine PIN. */
    fun encryptingStream(keys: VaultKeys, out: OutputStream): OutputStream {
        val public = TinkProtoKeysetFormat.parseKeysetWithoutSecret(keys.publicKeyset)
        val dataKey = KeysetHandle.generateNew(KeyTemplates.get(STREAM_TEMPLATE))
        val dataKeyBytes = TinkProtoKeysetFormat.serializeKeyset(dataKey, InsecureSecretKeyAccess.get())
        val sealedDataKey = public.getPrimitive(RegistryConfiguration.get(), HybridEncrypt::class.java)
            .encrypt(dataKeyBytes, AAD_DATA)
        val header = DataOutputStream(out)
        header.writeInt(DATA_MAGIC)
        header.writeBlock(sealedDataKey)
        header.flush()
        return dataKey.getPrimitive(RegistryConfiguration.get(), StreamingAead::class.java)
            .newEncryptingStream(out, AAD_DATA)
    }

    /** Liest den Kopf aus [input] und gibt den Klartext-Strom zurück. */
    fun decryptingStream(privateKey: KeysetHandle, input: InputStream): InputStream {
        val header = DataInputStream(input)
        if (header.readInt() != DATA_MAGIC) throw IOException("Keine Tresor-Datei")
        val sealedDataKey = header.readBlock()
        val dataKeyBytes = privateKey.getPrimitive(RegistryConfiguration.get(), HybridDecrypt::class.java)
            .decrypt(sealedDataKey, AAD_DATA)
        val dataKey = TinkProtoKeysetFormat.parseKeyset(dataKeyBytes, InsecureSecretKeyAccess.get())
        return dataKey.getPrimitive(RegistryConfiguration.get(), StreamingAead::class.java)
            .newDecryptingStream(input, AAD_DATA)
    }

    private fun sealPrivate(private: KeysetHandle, pin: CharArray, publicBytes: ByteArray): VaultKeys {
        val salt = ByteArray(16).also(random::nextBytes)
        val privateBytes = TinkProtoKeysetFormat.serializeKeyset(private, InsecureSecretKeyAccess.get())
        val pinSealed = AesGcmJce(pinKey(pin, salt, iterations)).encrypt(privateBytes, AAD_KEY)
        privateBytes.fill(0)
        return VaultKeys(iterations, salt, publicBytes, protector.wrap(pinSealed))
    }

    private fun pinKey(pin: CharArray, salt: ByteArray, rounds: Int): ByteArray {
        val spec = PBEKeySpec(pin, salt, rounds, 256)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    companion object {
        /** Rund eine halbe Sekunde auf einem aktuellen Handy (Empfehlung OWASP 2023). */
        const val DEFAULT_ITERATIONS = 600_000

        private const val HYBRID_TEMPLATE = "DHKEM_X25519_HKDF_SHA256_HKDF_SHA256_AES_256_GCM"
        private const val STREAM_TEMPLATE = "AES256_GCM_HKDF_1MB"
        private const val DATA_MAGIC = 0x4B505431 // "KPT1"
        private val AAD_KEY = "KaliPocket Tresor Schluessel v1".toByteArray()
        private val AAD_DATA = "KaliPocket Tresor Inhalt v1".toByteArray()

        init {
            HybridConfig.register()
            StreamingAeadConfig.register()
        }
    }
}

private fun DataOutputStream.writeBlock(bytes: ByteArray) {
    writeInt(bytes.size)
    write(bytes)
}

private fun DataInputStream.readBlock(): ByteArray {
    val size = readInt()
    if (size !in 0..MAX_BLOCK) throw IOException("Beschädigte Tresor-Datei")
    return ByteArray(size).also(::readFully)
}

private const val MAX_BLOCK = 64 * 1024
