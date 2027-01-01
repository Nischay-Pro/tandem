package app.tandemforactual.api.client

import app.tandemforactual.data.migration.MigrationSource
import java.io.File
import java.io.RandomAccessFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** A file that isn't the export it is imported as makes nothing: no budget, and no change to the open one. */
class MigrationRefusalTest {
    private val junk =
        listOf(
            "Milk, bread, eggs".encodeToByteArray(),
            ByteArray(512) { (it * 37 + 11).toByte() },
            ByteArray(0),
        )

    @Test
    fun junkIsRefusedBeforeANewBudgetIsMade(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = migrationClient(server, TempBudgetFiles())
            val file = File.createTempFile("junk-", ".csv")
            try {
                for (source in MigrationSource.entries) {
                    for (bytes in junk) {
                        file.writeBytes(bytes)
                        assertFails { client.importIntoNewBudget(source, bytes) }
                        assertFails {
                            client.importMigrationFileAsNewBudget(ByteArray(0), "Household", source, file.absolutePath)
                        }
                    }
                }
            } finally {
                file.delete()
            }
            assertTrue(server.uploaded.isEmpty())
            assertTrue(server.deletes.isEmpty())
        }

    @Test
    fun anOversizedArchiveIsRefusedUnreadBeforeANewBudgetIsMade(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = migrationClient(server, TempBudgetFiles())
            val file = File.createTempFile("large-", ".zip")
            try {
                RandomAccessFile(file, "rw").use { it.setLength(50L * 1024 * 1024 + 1) }
                val refused =
                    assertFailsWith<TandemApiException> {
                        client.importMigrationFileAsNewBudget(ByteArray(0), "Household", MigrationSource.YNAB4, file.absolutePath)
                    }
                assertEquals("archive_too_large", refused.errorCode)
            } finally {
                file.delete()
            }
            assertTrue(server.uploaded.isEmpty())
        }

    @Test
    fun junkLeavesTheOpenBudgetAsItWas(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = migrationClient(server, TempBudgetFiles())
            val messages = server.messages.size

            for (source in MigrationSource.entries) {
                assertFails { client.importMigrationToBudget("group", null, source, junk.first()) }
            }

            assertTrue(server.messages.size == messages)
        }

    @Test
    fun anImportTheBudgetWasResetUnderFails(): Unit =
        runBlocking {
            val server = FakeActualServer()
            val client = migrationClient(server, TempBudgetFiles())
            client.importMigrationToBudget("group", null, MigrationSource.MONARCH, monarchRow("mon-1"))

            server.uploadFailure = FILE_HAS_RESET
            val failure =
                assertFailsWith<TandemApiException> {
                    client.importMigrationToBudget("group", null, MigrationSource.MONARCH, monarchRow("mon-2"))
                }

            assertEquals("file_has_reset", failure.errorCode)
        }

    private fun monarchRow(id: String) =
        (
            "Date,Merchant,Category,Account,Original Statement,Notes,Amount,Tags,Transaction ID\n" +
                "2026-11-20,Bakery,Living: Food,Everyday,BAKERY,Bread,-4.25,,$id\n"
        ).encodeToByteArray()
}
