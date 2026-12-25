package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualDatabase
import app.tandemforactual.data.actual.BrokenDownloadException
import app.tandemforactual.data.actual.NotEnoughMemoryException
import app.tandemforactual.data.actual.ZipArchive
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.SealedKey
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpResponseData
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeFully
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking

class BudgetFileStreamTest {
    private val archive = File("../data/src/jvmTest/resources/actual/parity-envelope/budget.zip").readBytes()
    private val files = TempBudgetFiles()

    private fun server(body: (MockRequestHandleScope) -> HttpResponseData): ActualServerClient =
        ActualServerClient(
            HttpClient(
                MockEngine { request ->
                    when (request.url.encodedPath) {
                        "/sync/get-user-file-info" -> {
                            respond(
                                """{"status":"ok","data":{"fileId":"file","groupId":"group","name":"Direct"}}""",
                            )
                        }

                        else -> {
                            body(this)
                        }
                    }
                },
            ),
            "https://budget.example",
        ).apply { token = "session" }

    private suspend fun ActualServerClient.fetch(
        install: (String, SealedKey?) -> ActualDatabase = { path, sealed -> files.installFile("group", path, sealed) },
    ) = ActualDirectBudget.download(
        this,
        "file",
        { 0L },
        { "id" },
        expectedGroupId = null,
        unlock = { error("Not encrypted") },
        scratchDirectory = files.scratchDirectory,
        install = install,
    )

    @Test
    fun aDownloadIsUnpackedFromFilesAndLeavesNoneBehind(): Unit =
        runBlocking {
            server { it.respond(archive) }.fetch().closeNow()

            assertTrue(files.directory.resolve("group.sqlite").length() > 0)
            assertEquals(
                emptyList(),
                files.scratch
                    .list()
                    .orEmpty()
                    .toList(),
            )
        }

    @Test
    fun theDownloadedFileIsTheServersBytes(): Unit =
        runBlocking {
            val target = File.createTempFile("download", ".zip")
            server { it.respond(archive) }.download("file", target.path)
            assertContentEquals(archive, target.readBytes())
            target.delete()
        }

    @Test
    fun anArchiveWithoutADatabaseIsRefusedAndLeavesNothing(): Unit =
        runBlocking {
            val noDatabase = ZipArchive.write(mapOf("metadata.json" to "{}".encodeToByteArray()))

            assertEquals(
                "invalid-budget-archive",
                assertFailsWith<ActualServerException> { server { it.respond(noDatabase) }.fetch() }.reason,
            )
            assertEquals(
                emptyList(),
                files.scratch
                    .list()
                    .orEmpty()
                    .toList(),
            )
        }

    @Test
    fun aDamagedArchiveIsRefusedAndLeavesNothing(): Unit =
        runBlocking {
            val damaged = archive.copyOf().also { it[it.size / 3] = (it[it.size / 3] + 1).toByte() }

            assertEquals("invalid-budget-archive", assertFailsWith<ActualServerException> { server { it.respond(damaged) }.fetch() }.reason)
            assertEquals(
                "invalid-budget-archive",
                assertFailsWith<ActualServerException> { server { it.respond(ByteArray(500)) }.fetch() }.reason,
            )
            assertEquals(
                emptyList(),
                files.scratch
                    .list()
                    .orEmpty()
                    .toList(),
            )
        }

    @Test
    fun theArchiveIsDeletedEvenWhenTheDatabaseCannotBe(): Unit =
        runBlocking {
            assertFailsWith<IllegalStateException> {
                server { it.respond(archive) }.fetch { path, _ ->
                    File(path).delete()
                    File(path).resolve("kept").mkdirs()
                    error("disk")
                }
            }
            assertEquals(
                1,
                files.scratch
                    .list()
                    .orEmpty()
                    .size,
            )
        }

    @Test
    fun aFailedInstallLeavesNothing(): Unit =
        runBlocking {
            assertFailsWith<IllegalStateException> { server { it.respond(archive) }.fetch { _, _ -> error("disk") } }
            assertEquals(
                emptyList(),
                files.scratch
                    .list()
                    .orEmpty()
                    .toList(),
            )
        }

    @Test
    fun aFileThatCantBeDeletedAfterAnInstallDoesntFailTheDownload(): Unit =
        runBlocking {
            val stuck = files.scratch.resolve("download-id")
            val budget =
                server { it.respond(archive) }.fetch { path, sealed ->
                    stuck.delete()
                    stuck.mkdirs()
                    stuck.resolve("child").writeText("x")
                    files.installFile("group", path, sealed)
                }

            budget.closeNow()
            assertEquals(
                listOf("download-id"),
                files.scratch
                    .list()
                    .orEmpty()
                    .toList(),
            )
            stuck.deleteRecursively()
        }

    @Test
    fun aDiskThatFillsUpMidDownloadIsReportedAsAStorageFailure(): Unit =
        runBlocking {
            if (!File("/dev/full").exists()) return@runBlocking
            val failure = assertFailsWith<ActualServerException> { server { it.respond(archive) }.download("file", "/dev/full") }
            assertEquals("storage-failed", failure.reason)
        }

    @Test
    fun anInstallThatCantWriteIsReportedAsAStorageFailure(): Unit =
        runBlocking {
            val failure =
                assertFailsWith<ActualServerException> {
                    server { it.respond(archive) }.fetch { _, _ -> throw java.io.IOException("disk full") }
                }
            assertEquals("storage-failed", failure.reason)
            assertEquals(
                emptyList(),
                files.scratch
                    .list()
                    .orEmpty()
                    .toList(),
            )
        }

    @Test
    fun aStagedFileThatIsNotADatabaseIsReportedAsABrokenDownload(): Unit =
        runBlocking {
            val failure =
                assertFailsWith<ActualServerException> {
                    server { it.respond(archive) }.fetch { _, _ -> throw BrokenDownloadException("not a database", null) }
                }
            assertEquals("invalid-budget-archive", failure.reason)
        }

    @Test
    fun anArchiveWithAnEmptyDatabaseIsRefusedAndLeavesNothing(): Unit =
        runBlocking {
            val empty = ZipArchive.write(mapOf("db.sqlite" to ByteArray(0)))

            assertEquals("invalid-budget-archive", assertFailsWith<ActualServerException> { server { it.respond(empty) }.fetch() }.reason)
            assertEquals(
                emptyList(),
                files.scratch
                    .list()
                    .orEmpty()
                    .toList(),
            )
        }

    @Test
    fun aBudgetTheMemoryCantHoldIsReportedAsNotEnoughMemory(): Unit =
        runBlocking {
            val failure =
                assertFailsWith<ActualServerException> {
                    server { it.respond(archive) }.fetch { _, _ -> throw NotEnoughMemoryException("no memory") }
                }
            assertEquals("not-enough-memory", failure.reason)
            assertEquals(
                "This encrypted budget is too large to open on this device.",
                TandemApiException("not_enough_memory").message,
            )
        }

    @Test
    fun aDownloadOverTheLimitIsRefused(): Unit =
        runBlocking {
            val target = File.createTempFile("download", ".zip")
            val reason =
                assertFailsWith<ActualServerException> {
                    server { it.respond(ByteArray(1_000)) }.download("file", target.path, limit = 999)
                }.reason
            assertEquals("budget-too-large", reason)
            assertEquals("budget_too_large", TandemApiException("budget_too_large").errorCode)
            assertEquals("This budget is too large for Tandem to open.", TandemApiException("budget_too_large").message)
            target.delete()
        }

    @Test
    fun aFullOrMissingStorageIsReportedAsStorageNotNetwork(): Unit =
        runBlocking {
            val missing = files.directory.resolve("no/such/folder/download").path
            val reason = assertFailsWith<ActualServerException> { server { it.respond(archive) }.download("file", missing) }
            assertEquals(STORAGE_FAILED, reason.reason)
            assertNotNull(reason.cause)

            val noScratch =
                assertFailsWith<ActualServerException> {
                    ActualDirectBudget.download(
                        server { it.respond(archive) },
                        "file",
                        { 0L },
                        { "id" },
                        expectedGroupId = null,
                        unlock = { error("Not encrypted") },
                        scratchDirectory = files.directory.resolve("no/such/folder").path,
                    ) { _, _ -> error("unused") }
                }
            assertEquals(STORAGE_FAILED, noScratch.reason)
        }

    @Test
    fun theOpenBudgetCallReportsStorageFailuresWithTheirOwnCode(): Unit =
        runBlocking {
            val fake = FakeActualServer()
            val broken =
                object : ActualBudgetFiles by files {
                    override val scratchDirectory = files.directory.resolve("no/such/folder").path
                }
            val client = TandemApiClient(http = fake.http, budgetFiles = broken, today = { "2026-11-21" })
            client.signInWithPassword("https://budget.example", "test", "Phone")

            assertEquals("storage_failed", assertFailsWith<TandemApiException> { client.budget("group") }.errorCode)
        }

    @Test
    fun aDamagedDownloadHasItsOwnMessage(): Unit =
        runBlocking {
            val damaged =
                object : ActualBudgetFiles by files {
                    override fun installFile(
                        budgetId: String,
                        path: String,
                        sealed: SealedKey?,
                    ): ActualDatabase = throw BrokenDownloadException("damaged", null)
                }
            val client = TandemApiClient(http = FakeActualServer().http, budgetFiles = damaged, today = { "2026-11-21" })
            client.signInWithPassword("https://budget.example", "test", "Phone")

            val failure = assertFailsWith<TandemApiException> { client.budget("group") }
            assertEquals("invalid_budget_archive", failure.errorCode)
            assertEquals("The downloaded budget is damaged. Try again.", failure.message)
        }

    @Test
    fun cancellingADownloadLeavesNothingBehind(): Unit =
        runBlocking {
            val body = ByteChannel()
            body.writeFully(archive, 0, 100)
            val job = async(Dispatchers.IO) { server { it.respond(body) }.fetch() }
            while (files.scratch.list().isNullOrEmpty()) delay(10)
            delay(200)

            job.cancelAndJoin()

            assertEquals(
                emptyList(),
                files.scratch
                    .list()
                    .orEmpty()
                    .toList(),
            )
        }
}
