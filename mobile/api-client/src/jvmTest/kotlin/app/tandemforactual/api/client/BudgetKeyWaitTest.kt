package app.tandemforactual.api.client

import androidx.room3.Room
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.planning.BackupArchive
import app.tandemforactual.data.planning.OpenedBackup
import app.tandemforactual.data.store.BudgetsErasedException
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.noteBudgetErasure
import app.tandemforactual.data.store.readSyncState
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

/** What else can happen while a budget's key is being derived, held up here by a latch a cancelled caller can't break. */
class BudgetKeyWaitTest {
    private val server = FakeActualServer()
    private val files = SealingBudgetFiles()
    private val release = CountDownLatch(1)
    private val started = CompletableDeferred<Unit>()
    private val derivations = AtomicInteger()
    private val slow =
        BudgetKeyWork { unlock ->
            derivations.incrementAndGet()
            started.complete(Unit)
            release.await()
            unlock()
        }

    private suspend fun signedIn(
        files: ActualBudgetFiles = this.files,
        keyWork: BudgetKeyWork = BudgetKeyWork(),
    ) = TandemApiClient(http = server.http, budgetFiles = files, today = { "2026-11-21" }, keyWork = keyWork).also {
        it.signInWithPassword("https://budget.example", "test", "Phone")
    }

    private suspend fun TandemApiClient.openFailure(password: String?) =
        assertFailsWith<TandemApiException> { budget("locked", password) }.errorCode

    @Test
    fun anotherBudgetOpensWhileAKeyIsDerived(): Unit =
        runBlocking(Dispatchers.Default) {
            val client = signedIn(keyWork = slow)
            val waiting = async { client.budget("locked", "secret") }
            started.await()

            withTimeout(WAIT_MILLIS) {
                client.budget("group")
                signedIn(TempBudgetFiles()).budget("group")
            }

            release.countDown()
            assertSame(waiting.await(), client.budget("locked"))
        }

    @Test
    fun countingTheChangesOfAClosedCopyLetsOtherBudgetsOpen(): Unit =
        runBlocking(Dispatchers.Default) {
            signedIn().budget("locked", "secret").closeNow()
            val client = signedIn(keyWork = slow)
            val counting = async { client.deviceCopyChanges("locked", "secret") }
            started.await()

            withTimeout(WAIT_MILLIS) { client.budget("group") }

            release.countDown()
            assertEquals(0, counting.await().count)
            assertEquals(1, derivations.get())
        }

    @Test
    fun openingABudgetTwiceAtOnceDerivesAndDownloadsItOnce(): Unit =
        runBlocking(Dispatchers.Default) {
            val client = signedIn(keyWork = slow)
            val waiting = List(4) { async { client.budget("locked", "secret") } }
            started.await()
            delay(100)
            release.countDown()

            assertEquals(1, waiting.awaitAll().distinct().size)
            assertEquals(1, derivations.get())
            assertEquals(1, server.downloads.get())
        }

    @Test
    fun aCancelledWaitEndsAtOnceAndItsKeyIsDropped(): Unit =
        runBlocking(Dispatchers.Default) {
            val client = signedIn(keyWork = slow)
            val waiting = launch { client.budget("locked", "secret") }
            started.await()

            withTimeout(WAIT_MILLIS) { waiting.cancelAndJoin() }
            release.countDown()

            assertNull(client.budgetSecret("locked"))
            assertEquals("budget_password_required", client.openFailure(null), "a password nobody confirmed isn't kept")
            assertEquals(0, server.downloads.get())
            assertNotNull(client.budget("locked", "secret"))
        }

    @Test
    fun aBudgetRemovedElsewhereWhileItsKeyIsDerivedIsNotDownloadedAgain(): Unit =
        runBlocking(Dispatchers.Default) {
            signedIn().budget("locked", "secret").closeNow()
            val app = signedIn()
            val background = signedIn(keyWork = slow)
            val waiting = async { background.openFailure("secret") }
            started.await()

            withTimeout(WAIT_MILLIS) { app.removeBudget("locked") }
            release.countDown()

            assertEquals("no_device_copy", waiting.await())
            assertEquals(1, server.downloads.get())
            assertNull(files.sealedKeyInfo("locked"))
        }

    @Test
    fun aBudgetSignedOutOfOrClosedWhileItsKeyIsDerivedStaysClosed(): Unit =
        runBlocking(Dispatchers.Default) {
            signedIn().budget("locked", "secret").closeNow()
            val signingOut = signedIn(keyWork = slow)
            val closing = signedIn(keyWork = slow)
            val waiting = listOf(signingOut, closing).map { client -> async { client.openFailure("secret") } }
            started.await()
            delay(100)

            withTimeout(WAIT_MILLIS) {
                signingOut.forgetSession()
                closing.close()
            }
            release.countDown()

            assertEquals(listOf("sign_in_required", "no_device_copy"), waiting.awaitAll())
        }

    @Test
    fun aBudgetOpenedWhileTheServerChangesNeverUsesTheOldSignIn(): Unit =
        runBlocking {
            val client = signedIn()
            client.budget("locked", "secret")
            val opening =
                async(Dispatchers.Unconfined) {
                    client.budgetsOpenWithKey.first { it.isEmpty() }
                    assertFailsWith<TandemApiException> { client.withBudgetKey("group", null) { client.requireServer() } }.errorCode
                }

            client.connect("https://other.example")

            assertEquals("sign_in_required", withTimeout(WAIT_MILLIS) { opening.await() })
        }

    @Test
    fun aKeyNobodyWaitsForIsNeverStarted(): Unit =
        runBlocking(Dispatchers.Default) {
            val client = signedIn(keyWork = slow)
            val busy = listOf("first", "second").map { async { client.openFailure(it) } }
            while (derivations.get() < 2) delay(5)
            val waiting = launch { client.budget("locked", "third") }
            delay(100)

            withTimeout(WAIT_MILLIS) { waiting.cancelAndJoin() }
            release.countDown()

            assertEquals(List(2) { "budget_password_incorrect" }, busy.awaitAll())
            assertNotNull(client.budget("locked", "secret"))
            assertEquals(3, derivations.get())
        }

    @Test
    fun aKeyThatKeepsChangingOnTheServerIsGivenUpOn(): Unit =
        runBlocking {
            val changing =
                BudgetKeyWork { unlock ->
                    derivations.incrementAndGet()
                    server.keyTest += " "
                    unlock()
                }
            assertEquals("file_has_new_key", signedIn(keyWork = changing).openFailure("secret"))
            assertEquals(3, derivations.get())
            assertEquals(0, server.downloads.get())
        }

    @Test
    fun anOpenBudgetChecksADifferentPasswordAndABrokenDerivationCanBeTriedAgain(): Unit =
        runBlocking {
            var broken = true
            val counting =
                BudgetKeyWork { unlock ->
                    derivations.incrementAndGet()
                    check(!broken) { "no cipher" }
                    unlock()
                }
            val client = signedIn(keyWork = counting)
            assertFailsWith<IllegalStateException> { client.budget("locked", "secret") }
            broken = false

            client.openAhead("locked", "secret")
            client.openAhead("locked", "secret")
            assertEquals(2, derivations.get())
            val wrong = assertFailsWith<TandemApiException> { client.openAhead("locked", "nope") }
            assertEquals("budget_password_incorrect", wrong.errorCode)
            assertEquals(3, derivations.get())
        }

    @Test
    fun aBackgroundSyncThatCantOpenItsBudgetIsRecordedAndDerivesItsKeyOnce(): Unit =
        runBlocking {
            release.countDown()
            val cache = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            val repository = LocalBudgetRepository(cache) { 1_795_255_200_000L }
            signedIn().budget("locked", "secret")
            val client = signedIn(keyWork = slow)

            val wrong = assertFailsWith<TandemApiException> { client.openAheadOfSync("locked", "nope", repository) }

            assertEquals("budget_password_incorrect", wrong.errorCode)
            assertEquals("budget_password_incorrect", repository.readSyncState("locked")?.lastErrorCode)
            assertEquals(1, derivations.get())
            client.openAheadOfSync("locked", "secret", repository)
            assertNotNull(client.budgetSecret("locked"))
            cache.closeDatabase()
        }

    @Test
    fun aBackgroundSyncLeavesABudgetsFirstDownloadToTheSync(): Unit =
        runBlocking {
            release.countDown()
            val cache = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            val repository = LocalBudgetRepository(cache) { 1_795_255_200_000L }
            val client = signedIn(keyWork = slow)

            client.openAheadOfSync("locked", "secret", repository)

            assertEquals(0, server.downloads.get())
            assertNull(repository.readSyncState("locked"))
            assertNotNull(client.budget("locked", "secret"))
            assertEquals(1, server.downloads.get())
            cache.closeDatabase()
        }

    @Test
    fun aBackgroundSyncOpeningAfterAnEraseRecordsNothing(): Unit =
        runBlocking {
            release.countDown()
            val cache = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            val repository = LocalBudgetRepository(cache) { 1_795_255_200_000L }
            val client = signedIn(keyWork = slow)
            noteBudgetErasure()

            assertFailsWith<BudgetsErasedException> { client.openAheadOfSync("locked", "secret", repository) }

            assertNull(repository.readSyncState("locked"))
            cache.closeDatabase()
        }

    @Test
    fun aRestoreCancelledWhileItsKeyIsDerivedUploadsNothing(): Unit =
        runBlocking(Dispatchers.Default) {
            val file = signedIn().budgetBackup("locked", "secret", "Locked", null, null)
            val backup = BackupArchive.open(file, null) as OpenedBackup.Contents
            val client = signedIn(keyWork = slow)
            var uploading = false
            val restoring =
                launch { client.restoreBudgetAsNew(backup.database!!, null, "Restored", "secret") { uploading = true } }
            started.await()

            withTimeout(WAIT_MILLIS) { restoring.cancelAndJoin() }
            release.countDown()

            assertTrue(!uploading && server.uploaded.isEmpty() && server.createdKeys.isEmpty())
            assertTrue(files.directory.listFiles()!!.none { it.name.startsWith("restore-") })
        }

    private companion object {
        const val WAIT_MILLIS = 5_000L
    }
}
