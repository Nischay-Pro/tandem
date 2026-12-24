package app.tandemforactual.data.database

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.BrokenDownloadException
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFailsWith

class StagedDatabaseTest {
    private val driver = BundledSQLiteDriver()
    private val files = mutableListOf<File>()

    private fun staged(bytes: ByteArray): String =
        File
            .createTempFile("staged", ".sqlite")
            .also(files::add)
            .apply { writeBytes(bytes) }
            .path

    @Test
    fun aMissingFileIsABrokenDownload() {
        assertFailsWith<BrokenDownloadException> { checkStagedDatabase("/nonexistent/staged.sqlite", driver) }
    }

    @Test
    fun aFileWithoutTheSqliteHeaderIsABrokenDownload() {
        assertFailsWith<BrokenDownloadException> { checkStagedDatabase(staged("not a database at all".encodeToByteArray()), driver) }
        assertFailsWith<BrokenDownloadException> { checkStagedDatabase(staged(byteArrayOf(1, 2, 3)), driver) }
    }

    @Test
    fun aValidHeaderOverABrokenBodyIsABrokenDownload() {
        val body = "SQLite format 3\u0000".encodeToByteArray() + ByteArray(4_096) { 0x5a }
        assertFailsWith<BrokenDownloadException> { checkStagedDatabase(staged(body), driver) }
    }

    @Test
    fun anEmptyFileIsLeftToTheCaller() {
        checkStagedDatabase(staged(ByteArray(0)), driver)
    }

    @AfterTest
    fun cleanUp() {
        files.forEach { File(it.path + "-wal").delete() }
        files.forEach(File::delete)
    }
}
