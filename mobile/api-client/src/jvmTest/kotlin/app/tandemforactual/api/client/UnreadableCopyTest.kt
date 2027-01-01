package app.tandemforactual.api.client

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteException
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.MAX_SET_ASIDE_COPIES
import app.tandemforactual.data.database.SetAsideCopy
import app.tandemforactual.data.database.SpoiledCopies
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive

class UnreadableCopyTest {
    private val server = FakeActualServer()
    private val sealing = SealingBudgetFiles()
    private val directory = sealing.directory

    /** Sets aside, discards and notes files as the device ones do, and reads the copy with [failure] when it's set. */
    private inner class Files : ActualBudgetFiles by sealing {
        var failure: Pair<Int, String>? = null
        var keyInfo: String? = null
        val notices = mutableSetOf<String>()

        private fun current(budgetId: String) = listOf("$budgetId.sqlite", "$budgetId.sealed").map(directory::resolve)

        fun setAsideFiles() =
            directory
                .listFiles()
                .orEmpty()
                .filter { "-reset-" in it.name }
                .sortedBy { it.name }

        override fun sealedKeyInfo(budgetId: String): String? = sealing.sealedKeyInfo(budgetId)?.let { keyInfo ?: it }

        override fun open(budgetId: String): ActualDatabase? {
            val file = directory.resolve("$budgetId.sqlite").takeIf { it.isFile } ?: return null
            val real = BundledSQLiteDriver().open(file.path)
            return ActualDatabase(
                object : SQLiteConnection by real {
                    override fun prepare(sql: String): SQLiteStatement {
                        val refused = failure?.takeIf { "sqlite_master" in sql } ?: return real.prepare(sql)
                        throw SQLiteException("Error code: ${refused.first}, message: ${refused.second}")
                    }
                },
            )
        }

        override val spoiled =
            object : SpoiledCopies {
                override fun discard(budgetId: String) = current(budgetId).forEach { it.delete() }

                override fun setAside(
                    budgetId: String,
                    label: String,
                ) {
                    val copy = current(budgetId).first { it.isFile }
                    check(copy.renameTo(directory.resolve("$budgetId-$label-${setAsideFiles().size}.sqlite")))
                    this@Files.notices += budgetId
                }

                override val notices: Set<String> get() = this@Files.notices.toSet()

                override fun forgetNotice(budgetId: String) {
                    this@Files.notices -= budgetId
                }
            }

        override fun retire(
            budgetId: String,
            label: String,
        ) {
            val copy = current(budgetId).first { it.isFile }
            check(copy.renameTo(directory.resolve("$budgetId-$label-new.sqlite")))
            setAsideFiles().dropLast(MAX_SET_ASIDE_COPIES).forEach { it.delete() }
        }

        override fun setAsideCopies(budgetId: String): List<SetAsideCopy> =
            setAsideFiles().filter { it.name.startsWith("$budgetId-reset-") }.map { copy ->
                SetAsideCopy(keyInfo = null) { ActualDatabase(BundledSQLiteDriver().open(copy.path)) }
            }
    }

    private val files = Files()

    private suspend fun signedIn() =
        TandemApiClient(http = server.http, budgetFiles = files, today = { "2026-11-21" }).also {
            it.signInWithPassword("https://budget.example", "test", "Phone")
        }

    private suspend fun TandemApiClient.hasPayee(
        budgetId: String,
        name: String,
    ) = budget(budgetId, "secret".takeIf { budgetId == "locked" })
        .snapshot("2026-11-21")
        .records
        .any { it.type == "payee" && it.body["name"] == JsonPrimitive(name) }

    private suspend fun downloaded(budgetId: String) {
        signedIn().budget(budgetId, "secret".takeIf { budgetId == "locked" }).closeNow()
    }

    private fun earlierCopy(budgetId: String) = directory.resolve("$budgetId-reset-1.sqlite").apply { writeText("set aside earlier") }

    @Test
    fun aCopyThatCantBeReadRightNowStaysAsItIs(): Unit =
        runBlocking {
            signedIn().run {
                createBudgetPayee("group", "Maple Court Hardware", null)
                budget("group").closeNow()
            }
            val copy = directory.resolve("group.sqlite")
            val before = copy.readBytes()
            listOf(10 to "disk I/O error", 13 to "database or disk is full", 5 to "database is locked").forEach { failure ->
                files.failure = failure
                val thrown = assertFailsWith<SQLiteException> { signedIn().budget("group") }
                assertTrue(failure.second in thrown.message.orEmpty())
                assertContentEquals(before, copy.readBytes())
            }
            assertTrue(files.setAsideFiles().isEmpty())
            assertTrue(files.notices.isEmpty())

            files.failure = null
            assertTrue(signedIn().hasPayee("group", "Maple Court Hardware"))
        }

    @Test
    fun aDamagedPlainCopyIsSetAsideAndDownloadedAgain(): Unit =
        runBlocking {
            listOf<(File) -> Unit>(
                { it.writeText("not a database") },
                { file -> file.writeBytes(file.readBytes().also { bytes -> bytes.fill(0x5A, 100, 4096) }) },
            ).forEachIndexed { index, damage ->
                downloaded("group")
                val copy = directory.resolve("group.sqlite")
                damage(copy)
                val damaged = copy.readBytes()
                val client = signedIn()

                client.budget("group").closeNow()

                assertEquals(index + 1, files.setAsideFiles().size)
                assertContentEquals(damaged, files.setAsideFiles().last().readBytes())
                assertEquals(setOf("group"), client.unreadableCopyNotices.value)
                assertTrue(client.setAsideCopyMayHoldChanges("group"))

                client.forgetUnreadableCopyNotice("group")
                assertTrue(client.unreadableCopyNotices.value.isEmpty())
                copy.delete()
            }
        }

    @Test
    fun aDamagedSealedCopyIsSetAsideBesideTheEarlierOne(): Unit =
        runBlocking {
            downloaded("locked")
            val earlier = earlierCopy("locked")
            directory.resolve("locked.sealed").writeText("not a database")

            signedIn().budget("locked", "secret").closeNow()

            assertEquals("set aside earlier", earlier.readText())
            assertEquals(2, files.setAsideFiles().size)
            assertEquals(setOf("locked"), files.notices)
        }

    @Test
    fun aWrongPasswordNeverCountsAsDamage(): Unit =
        runBlocking {
            downloaded("locked")
            val copy = directory.resolve("locked.sealed")
            copy.writeText("not a database")

            val refused = assertFailsWith<TandemApiException> { signedIn().budget("locked", "nope") }

            assertEquals("budget_password_incorrect", refused.errorCode)
            assertEquals("not a database", copy.readText())
            assertTrue(files.setAsideFiles().isEmpty())
        }

    @Test
    fun damagedKeyDetailsSetTheCopyAside(): Unit =
        runBlocking {
            downloaded("locked")
            listOf("{", "").forEachIndexed { index, unusable ->
                files.keyInfo = unusable

                signedIn().budget("locked", "secret").closeNow()

                assertEquals(index + 1, files.setAsideFiles().size)
            }
        }

    @Test
    fun aHalfMadeCopyIsRemovedAndNothingElse(): Unit =
        runBlocking {
            val copy = directory.resolve("group.sqlite")
            val earlier = earlierCopy("group")
            listOf(
                "CREATE TABLE notes (id TEXT)",
                "CREATE TABLE tandem_direct_sync (id INTEGER PRIMARY KEY, file_id TEXT)",
            ).forEach { sql ->
                copy.delete()
                val halfMade = ActualDatabase(BundledSQLiteDriver().open(copy.path))
                halfMade.execute(sql)
                halfMade.close()

                signedIn().budget("group").closeNow()

                assertEquals(listOf(earlier), files.setAsideFiles())
                assertTrue(files.notices.isEmpty())
            }
        }

    @Test
    fun aFullSetOfSetAsideCopiesIsNeverDeletedForAnotherOne(): Unit =
        runBlocking {
            downloaded("group")
            repeat(3) { directory.resolve("group-reset-$it.sqlite").writeText("set aside $it") }
            val copy = directory.resolve("group.sqlite")
            copy.writeText("not a database")

            val client = signedIn()
            val refused = assertFailsWith<TandemApiException> { client.budget("group") }

            assertEquals(DEVICE_COPY_UNREADABLE_ERROR, refused.errorCode)
            assertEquals("Tandem can’t read its copy of this budget. Download it again.", refused.message)
            client.retireUnusableBudget("group")
            assertEquals("not a database", copy.readText())
            assertEquals(3, files.setAsideFiles().size)
            assertFalse(files.notices.contains("group"))

            client.retireBudget("group")
            assertEquals(3, files.setAsideFiles().size)
            assertFalse(directory.resolve("group-reset-0.sqlite").exists())
            assertTrue(files.notices.isEmpty())
            client.budget("group").closeNow()
        }

    @Test
    fun aDamagedSetAsideCopyDoesntHideAReadableOne(): Unit =
        runBlocking {
            downloaded("group")
            directory.resolve("household-reset-1.sqlite").writeText("not a database")
            directory.resolve("group.sqlite").copyTo(directory.resolve("household-reset-2.sqlite"))

            val client = signedIn()
            client.budget("group")

            assertEquals(listOf("household"), client.earlierBudgetCopies("group").map { it.budgetId })
        }

    @Test
    fun aCopyThatCantOpenAgainIsSetAsideBesideTheEarlierOnes(): Unit =
        runBlocking {
            downloaded("group")
            val earlier = earlierCopy("group")

            val client = signedIn()
            client.retireUnusableBudget("group")

            assertEquals("set aside earlier", earlier.readText())
            assertEquals(2, files.setAsideFiles().size)
            assertEquals(setOf("group"), client.unreadableCopyNotices.value)
        }

    @Test
    fun onlyAFullSetOfCopiesCanLoseOneToAnotherDownload(): Unit =
        runBlocking {
            downloaded("group")
            val client = signedIn()
            repeat(2) { directory.resolve("group-reset-$it.sqlite").writeText("not a database") }
            assertFalse(client.downloadAgainMayDropChanges("group"))

            directory.resolve("group-reset-2.sqlite").writeText("not a database")

            assertTrue(client.downloadAgainMayDropChanges("group"))
        }

    @Test
    fun noNoticesWithoutAPlaceForCopies(): Unit =
        runBlocking {
            val client = TandemApiClient()
            client.forgetUnreadableCopyNotice("group")
            assertTrue(client.unreadableCopyNotices.value.isEmpty())
        }
}
