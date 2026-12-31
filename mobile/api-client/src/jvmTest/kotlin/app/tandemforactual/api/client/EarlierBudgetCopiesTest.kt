package app.tandemforactual.api.client

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.ActualDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

class EarlierBudgetCopiesTest {
    @Test
    fun findsOtherCopiesOfTheOpenBudgetsFile(): Unit =
        runBlocking {
            val files = TempBudgetFiles()
            val client = signedIn(files)
            client.budget("group")
            files.copyOf("household-2025", "file")
            files.copyOf("holiday-fund", "another-file")
            files.copyOf("household-2024", "file", name = "household-2024-reset-1000")
            files.directory.resolve("damaged.sqlite").writeText("not a database")

            val found = client.earlierBudgetCopies("group")

            assertEquals(
                listOf(
                    EarlierBudgetCopy("household-2024", current = false, nowEncrypted = false),
                    EarlierBudgetCopy("household-2025", current = true, nowEncrypted = false),
                ),
                found.sortedBy { it.budgetId },
            )
        }

    @Test
    fun saysWhenTheFileIsEncryptedNowAndLeavesEncryptedCopiesAlone(): Unit =
        runBlocking {
            val files = SealingBudgetFiles()
            val client = signedIn(files)
            client.budget("locked", "secret")
            val plain = files.directory
            copyIn(plain.resolve("household-2025.sqlite").path, "encrypted")

            assertEquals(
                listOf(EarlierBudgetCopy("household-2025", current = true, nowEncrypted = true)),
                client.earlierBudgetCopies("locked"),
            )
            client.budget("group")
            assertEquals(emptyList(), client.earlierBudgetCopies("group"), "a sealed copy can't say")
        }

    @Test
    fun namesTheFileOfAnOpenBudgetOnly(): Unit =
        runBlocking {
            val client = signedIn(TempBudgetFiles())

            assertEquals(null, client.openFileId("group"))
            client.budget("group")
            assertEquals("file", client.openFileId("group"))
        }

    @Test
    fun knowsWhetherACopyIsStillHere(): Unit =
        runBlocking {
            val files = TempBudgetFiles()
            files.copyOf("household-2025", "file")
            val client = signedIn(files)

            assertEquals(true, client.hasDeviceCopy("household-2025"))
            assertEquals(false, client.hasDeviceCopy("household-2024"))
            assertEquals(false, TandemApiClient().hasDeviceCopy("household-2025"))
        }

    @Test
    fun findsNothingUntilTheBudgetIsOpen(): Unit =
        runBlocking {
            val files = TempBudgetFiles()
            files.copyOf("household-2025", "file")

            assertEquals(emptyList(), signedIn(files).earlierBudgetCopies("group"))
            assertEquals(emptyList(), TandemApiClient().earlierBudgetCopies("group"))
        }

    private suspend fun signedIn(files: app.tandemforactual.data.database.ActualBudgetFiles) =
        TandemApiClient(http = FakeActualServer().http, budgetFiles = files).also {
            it.signInWithPassword("https://budget.example", "test", "Phone")
        }

    private fun TempBudgetFiles.copyOf(
        budgetId: String,
        fileId: String,
        name: String = budgetId,
    ) = copyIn(directory.resolve("$name.sqlite").path, fileId)

    private fun copyIn(
        path: String,
        fileId: String,
    ) {
        val db = ActualDatabase(BundledSQLiteDriver().open(path))
        db.execute("CREATE TABLE tandem_direct_sync (id INTEGER PRIMARY KEY, file_id TEXT NOT NULL)")
        db.execute("INSERT INTO tandem_direct_sync VALUES (1, ?)", fileId)
        db.close()
    }
}
