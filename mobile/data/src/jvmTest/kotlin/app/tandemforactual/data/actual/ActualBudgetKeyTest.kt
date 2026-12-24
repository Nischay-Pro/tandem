package app.tandemforactual.data.actual

import java.io.File
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class ActualBudgetKeyTest {
    private fun b64(value: String) = Base64.getDecoder().decode(value)

    private val key = ActualBudgetKey.derive("key-1", "budget-secret", SALT, ActualKeyCheck.LEGACY_ITERATIONS)

    @Test
    fun matchesNodeCrypto() {
        assertEquals("BYzuaAtJ+gCvEI2r8MSP5oDKG0MCicdzp3u7noaAnoo=", key.base64)
        assertEquals("key-1", key.keyId)
        assertEquals(
            "BYzuaAtJ+gCvEI2r8MSP5oDKG0MCicdzp3u7noaAnoo=",
            java.util.Base64
                .getEncoder()
                .encodeToString(key.secret),
        )
        val sealed = EncryptedData(b64("AAECAwQFBgcICQoL"), b64("enrpLX31X8XrJ/bPJQxKkA=="), b64("kqk5F9rPn/XdOTg4p9mtIq2eDg=="))
        assertEquals("tandem test message", key.decrypt(sealed).decodeToString())
        val meta =
            buildJsonObject {
                put("iv", "AAECAwQFBgcICQoL")
                put("authTag", "enrpLX31X8XrJ/bPJQxKkA==")
            }
        assertEquals("tandem test message", key.decrypt(sealed.data, meta).decodeToString())
        assertFailsWith<Exception> { ActualBudgetKey.derive("key-1", "wrong", SALT, ActualKeyCheck.LEGACY_ITERATIONS).decrypt(sealed) }
    }

    @Test
    fun roundTrips() {
        val sealed = key.encrypt("hello".encodeToByteArray())
        assertEquals(12, sealed.iv.size)
        assertEquals(16, sealed.authTag.size)
        assertContentEquals("hello".encodeToByteArray(), ActualBudgetKey.fromBase64("key-1", key.base64).decrypt(sealed))
    }

    @Test
    fun decryptsADownloadedFileInPlace() {
        val plain = ByteArray(100_000) { (it % 251).toByte() }
        val sealed = key.encrypt(plain)
        val meta =
            buildJsonObject {
                put("iv", Base64.getEncoder().encodeToString(sealed.iv))
                put("authTag", Base64.getEncoder().encodeToString(sealed.authTag))
            }
        val file = File.createTempFile("sealed", ".bin").apply { writeBytes(sealed.data) }

        key.decryptFile(file.path, file.path, meta)

        assertContentEquals(plain, file.readBytes())
        file.writeBytes(sealed.data.copyOf().also { it[0] = (it[0] + 1).toByte() })
        assertFailsWith<BrokenDownloadException> { key.decryptFile(file.path, file.path, meta) }
        file.delete()
        assertFailsWith<IllegalStateException> { key.decryptFile(file.path, file.path, meta) }
    }

    private fun metaOf(sealed: EncryptedData) =
        buildJsonObject {
            put("iv", Base64.getEncoder().encodeToString(sealed.iv))
            put("authTag", Base64.getEncoder().encodeToString(sealed.authTag))
        }

    @Test
    fun refusesToDecryptAFileThatCantFitThreeTimesBeforeReadingIt() {
        val sealed = key.encrypt(ByteArray(10_000))
        val file = File.createTempFile("sealed", ".bin").apply { writeBytes(sealed.data) }
        val target = File.createTempFile("plain", ".bin").apply { delete() }

        assertFailsWith<NotEnoughMemoryException> { key.decryptFile(file.path, target.path, metaOf(sealed), available = 20_000) }

        assertFalse(target.exists())
        key.decryptFile(file.path, target.path, metaOf(sealed))
        assertEquals(10_000, target.length())
        file.delete()
        target.delete()
    }

    @Test
    fun anEmptyOrCutOffEncryptedFileIsABrokenDownload() {
        val sealed = key.encrypt(ByteArray(10_000))
        val file = File.createTempFile("sealed", ".bin")
        val target = File.createTempFile("plain", ".bin")

        file.writeBytes(ByteArray(0))
        assertFailsWith<BrokenDownloadException> { key.decryptFile(file.path, target.path, metaOf(sealed)) }
        file.writeBytes(sealed.data.copyOf(sealed.data.size / 2))
        assertFailsWith<BrokenDownloadException> { key.decryptFile(file.path, target.path, metaOf(sealed)) }
        file.delete()
        target.delete()
    }

    private companion object {
        const val SALT = "c2FsdC1mb3ItdGFuZGVt"
    }
}
