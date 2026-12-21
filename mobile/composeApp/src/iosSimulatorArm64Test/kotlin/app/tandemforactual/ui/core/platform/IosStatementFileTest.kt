package app.tandemforactual.ui.core.platform

import app.tandemforactual.ui.core.MAX_STATEMENT_IMPORT_BYTES
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_import_file_unreadable
import app.tandemforactual.ui.generated.resources.accounts_import_too_large
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.uuid.Uuid
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.create

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosStatementFileTest {
    private val paths = mutableListOf<String>()

    @AfterTest
    fun removeFiles() {
        paths.forEach { NSFileManager.defaultManager.removeItemAtPath(it, error = null) }
    }

    private fun file(bytes: ByteArray): String {
        val path = NSTemporaryDirectory() + "statement-${Uuid.random()}.csv"
        val data =
            if (bytes.isEmpty()) {
                NSData()
            } else {
                bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
            }
        check(NSFileManager.defaultManager.createFileAtPath(path, contents = data, attributes = null))
        paths += path
        return path
    }

    @Test
    fun aBinaryFileArrivesByteForByte() {
        val bytes = ByteArray(300_001) { index -> (index % 256).toByte() }

        val picked = readStatementFile(file(bytes), "receipt.pdf", binary = true)

        assertContentEquals(bytes, picked.bytes)
        assertNull(picked.contents)
        assertNull(picked.errorMessage)
    }

    @Test
    fun aTextStatementIsDecodedAfterLoading() {
        val text = "Date,Payee,Amount\n2026-12-01,Café,-4.50\n"
        val loaded = loadStatementFile(file(text.encodeToByteArray()), "bank.csv", binary = false)

        val picked = loaded.toPickedFile()

        assertEquals("bank.csv", picked.name)
        assertEquals(text, picked.contents)
        assertNull(picked.errorMessage)
    }

    @Test
    fun anEmptyStatementReadsAsEmptyText() {
        val picked = readStatementFile(file(ByteArray(0)), "empty.csv", binary = false)

        assertEquals("", picked.contents)
        assertNull(picked.errorMessage)
    }

    @Test
    fun aMissingFileSaysItCannotBeRead() {
        val picked = readStatementFile(NSTemporaryDirectory() + "missing-${Uuid.random()}.csv", "missing.csv", binary = false)

        assertNull(picked.contents)
        assertEquals(uiText(Res.string.accounts_import_file_unreadable), picked.errorMessage)
    }

    @Test
    fun aStatementOverTheLimitIsRefusedBeforeItIsRead() {
        val picked = readStatementFile(file(ByteArray(MAX_STATEMENT_IMPORT_BYTES + 1)), "huge.csv", binary = false)

        assertNull(picked.contents)
        assertEquals(uiText(Res.string.accounts_import_too_large), picked.errorMessage)
    }
}
