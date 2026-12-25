package app.tandemforactual.ui.feature.settings

import app.tandemforactual.ui.core.WATCH_LIST_REFRESH_MILLIS
import app.tandemforactual.ui.core.WATCH_LIST_REFRESH_WINDOW_MILLIS
import app.tandemforactual.ui.core.platform.BluetoothState
import app.tandemforactual.ui.core.platform.WatchAttemptFailure
import app.tandemforactual.ui.core.platform.WatchLinkWindow
import app.tandemforactual.ui.core.platform.WatchLinking
import app.tandemforactual.ui.core.platform.WatchListing
import app.tandemforactual.ui.core.platform.WatchProofKind
import app.tandemforactual.ui.core.platform.WatchWindowStatus
import app.tandemforactual.ui.core.platform.refusedForGood
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull

/** A window the test drives by hand. */
internal class FakeLinkWindow : WatchLinkWindow {
    override val status = MutableStateFlow(WatchWindowStatus.WAITING)
    override val failures = MutableStateFlow<List<WatchAttemptFailure>>(emptyList())
    var closed = false

    fun fail(failure: WatchAttemptFailure) {
        failures.value += failure
    }

    override fun close() {
        closed = true
    }
}

/** Linking without Bluetooth: QR codes start with tandemlink: and a code is 8 letters or digits. */
internal class FakeWatchLinking : WatchLinking {
    override var canLink = true
    override val linkedCount = MutableStateFlow(0)
    override val bluetooth = MutableStateFlow(BluetoothState.ON)
    var listed: List<WatchListing>? = emptyList()
    var unlinkWorks = true
    var turnedOn = 0
    val unlinked = mutableListOf<String>()
    val forgotten = mutableListOf<String>()
    val windows = mutableListOf<FakeLinkWindow>()
    lateinit var answer: suspend (WatchProofKind, Int) -> String?

    val window: FakeLinkWindow get() = windows.last()

    override fun turnOnBluetooth() {
        turnedOn++
    }

    var reads = 0

    override suspend fun watches(): List<WatchListing>? {
        reads++
        return listed
    }

    override suspend fun unlink(id: String): Boolean {
        if (unlinkWorks) {
            unlinked += id
            listed = listed?.map { if (it.id == id) it.copy(unlinking = true) else it }
        }
        return unlinkWorks
    }

    override suspend fun forget(id: String): Boolean {
        if (unlinkWorks) {
            forgotten += id
            listed = listed?.filterNot { it.id == id }
        }
        return unlinkWorks
    }

    override fun proof(
        kind: WatchProofKind,
        text: String,
    ): String? =
        when (kind) {
            WatchProofKind.QR_CODE -> text.takeIf { it.startsWith("tandemlink:") }
            WatchProofKind.CODE -> text.filter { it.isLetterOrDigit() }.uppercase().takeIf { it.length == 8 }
        }

    suspend fun ask(
        kind: WatchProofKind,
        attempt: Int = window.failures.value.size,
    ): String? = answer(kind, attempt)

    override fun open(proof: suspend (WatchProofKind, Int) -> String?): WatchLinkWindow {
        answer = proof
        return FakeLinkWindow().also { windows += it }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class WatchLinkFlowTest {
    private val linking = FakeWatchLinking()

    private fun TestScope.started(): WatchLinkFlow =
        WatchLinkFlow(linking, backgroundScope, SLOW_MS).also {
            it.start()
            runCurrent()
        }

    @Test
    fun theScreenFollowsWhatTheWatchShowsAndHandsOverTheTypedCode() =
        runTest {
            val flow = started()
            val answer = async { linking.ask(WatchProofKind.CODE) }
            runCurrent()

            assertEquals(WatchProofKind.CODE, flow.state.value.mode)
            assertEquals(LinkNotice.WATCH_SHOWS_CODE, flow.state.value.notice)
            assertTrue(flow.typed("abcd efgh"))
            assertEquals("ABCDEFGH", answer.await())
            assertEquals(LinkStage.CHECKING, flow.state.value.stage)
            assertNull(flow.state.value.notice)
        }

    @Test
    fun aCodeTypedWithNoPromptOpenIsNotGivenToALaterAttempt() =
        runTest {
            val flow = started()
            assertTrue(flow.typed("abcd efgh"))
            assertEquals(LinkNotice.CODE_KEPT, flow.state.value.notice)

            linking.window.fail(WatchAttemptFailure.CANCELLED)
            runCurrent()
            val answer = async { linking.ask(WatchProofKind.CODE) }
            runCurrent()

            assertFalse(answer.isCompleted)
            answer.cancel()
        }

    @Test
    fun onlyAQrCodeReadWhileTheWatchAsksIsHandedOverAndOnlyOnce() =
        runTest {
            val flow = started()
            flow.scanned("tandemlink:1.a")
            assertEquals(LinkStage.WAITING, flow.state.value.stage)

            val answer = async { linking.ask(WatchProofKind.QR_CODE) }
            runCurrent()
            flow.scanned("tandemlink:1.a")
            flow.scanned("tandemlink:1.b")

            assertEquals("tandemlink:1.a", answer.await())
            assertEquals(LinkStage.CHECKING, flow.state.value.stage)
            assertNull(flow.state.value.notice)
        }

    @Test
    fun otherCodesAndShortCodesSayWhatIsWrong() =
        runTest {
            val flow = started()
            backgroundScope.async { linking.ask(WatchProofKind.QR_CODE) }
            runCurrent()

            flow.scanned("https://example.org")
            assertEquals(LinkNotice.NOT_A_LINK_QR, flow.state.value.notice)
            assertFalse(flow.typed("ABC"))
            assertEquals(LinkNotice.INCOMPLETE_CODE, flow.state.value.notice)
            assertEquals(LinkStage.WAITING, flow.state.value.stage)
            flow.close()
        }

    @Test
    fun aFailedAttemptGoesBackToWaitingWithWhatToDo() =
        runTest {
            val flow = started()
            mapOf(
                WatchAttemptFailure.WRONG_CODE to LinkNotice.WRONG_CODE,
                WatchAttemptFailure.LOST to LinkNotice.LOST,
                WatchAttemptFailure.UPDATE to LinkNotice.UPDATE,
                WatchAttemptFailure.NOT_SAVED to LinkNotice.NOT_SAVED,
                WatchAttemptFailure.CANCELLED to null,
            ).forEach { (failure, notice) ->
                val answer = async { linking.ask(WatchProofKind.CODE) }
                runCurrent()
                flow.typed("ABCDEFGH")
                answer.await()
                linking.window.fail(failure)
                runCurrent()

                assertEquals(LinkStage.WAITING, flow.state.value.stage)
                assertEquals(notice, flow.state.value.notice)
            }
        }

    @Test
    fun everyFailureNoticeGoesWhenTheWatchAsksAgainInTheSameMode() =
        runTest {
            val flow = started()
            val failures =
                listOf(
                    WatchAttemptFailure.WRONG_CODE,
                    WatchAttemptFailure.LOST,
                    WatchAttemptFailure.UPDATE,
                    WatchAttemptFailure.NOT_SAVED,
                )
            failures.forEach { failure ->
                val first = async { linking.ask(WatchProofKind.CODE) }
                runCurrent()
                flow.typed("ABCDEFGH")
                first.await()
                linking.window.fail(failure)
                runCurrent()
                assertNotNull(flow.state.value.notice)

                val again = async { linking.ask(WatchProofKind.CODE) }
                runCurrent()
                assertNull(flow.state.value.notice)
                flow.typed("ABCDEFGH")
                assertEquals("ABCDEFGH", again.await())
            }
        }

    @Test
    fun theWarningAboutAWatchThatIsNotGenuineStaysWhenTheWatchAsksAgain() =
        runTest {
            val flow = started()
            linking.window.fail(WatchAttemptFailure.NOT_GENUINE)
            runCurrent()

            val again = async { linking.ask(WatchProofKind.CODE) }
            runCurrent()

            assertEquals(LinkNotice.NOT_GENUINE, flow.state.value.notice)
            flow.typed("ABCDEFGH")
            assertEquals(null, flow.state.value.notice)
            again.cancel()
        }

    @Test
    fun theKeptCodeNoticeGoesWhenTheWatchAsksForTheQrCodeInstead() =
        runTest {
            val flow = started()
            flow.typed("ABCDEFGH")
            assertEquals(LinkNotice.CODE_KEPT, flow.state.value.notice)

            val kept = async { linking.ask(WatchProofKind.QR_CODE) }
            runCurrent()

            assertNotEquals(LinkNotice.CODE_KEPT, flow.state.value.notice)
            kept.cancel()
        }

    @Test
    fun theExpiredNoticeGoesWhenTheWatchAsksAgainInTheSameMode() =
        runTest {
            val flow = started()
            val expired = async { withTimeoutOrNull(1) { linking.ask(WatchProofKind.CODE) } }
            runCurrent()
            advanceTimeBy(2)
            runCurrent()
            expired.await()
            assertEquals(LinkNotice.EXPIRED, flow.state.value.notice)

            val again = async { linking.ask(WatchProofKind.CODE) }
            runCurrent()

            assertNull(flow.state.value.notice)
            again.cancel()
        }

    @Test
    fun aWatchThatFailsTheCheckBeforeAskingIsNotCalledAWrongCode() =
        runTest {
            val flow = started()

            linking.window.fail(WatchAttemptFailure.NOT_GENUINE)
            runCurrent()

            assertEquals(LinkNotice.NOT_GENUINE, flow.state.value.notice)
        }

    @Test
    fun aCodeTypedBeforeTheWatchAsksIsKeptUntilItDoes() =
        runTest {
            val flow = started()

            assertTrue(flow.typed("abcd efgh"))
            assertEquals(LinkNotice.CODE_KEPT, flow.state.value.notice)
            assertEquals(LinkStage.WAITING, flow.state.value.stage)

            assertEquals("ABCDEFGH", linking.ask(WatchProofKind.CODE))
            assertEquals(LinkStage.CHECKING, flow.state.value.stage)
        }

    @Test
    fun aCodeTypedWhileTheWatchAsksForItsQrCodeSaysToScanIt() =
        runTest {
            val flow = started()
            val answer = backgroundScope.async { linking.ask(WatchProofKind.QR_CODE) }
            runCurrent()

            assertTrue(flow.typed("ABCDEFGH"))

            assertEquals(LinkNotice.WATCH_SHOWS_QR, flow.state.value.notice)
            assertEquals(LinkStage.WAITING, flow.state.value.stage)
            assertFalse(answer.isCompleted)
        }

    @Test
    fun aKeptCodeGoesOnlyToTheAttemptItWasTypedIn() =
        runTest {
            val flow = started()
            flow.typed("ABCDEFGH")

            val later = async { linking.ask(WatchProofKind.CODE, attempt = 1) }
            runCurrent()

            assertFalse(later.isCompleted)
            flow.close()
        }

    @Test
    fun startingAgainDropsAKeptCode() =
        runTest {
            val flow = started()
            flow.typed("ABCDEFGH")

            flow.start()
            runCurrent()
            val answer = async { linking.ask(WatchProofKind.CODE) }
            runCurrent()

            assertFalse(answer.isCompleted)
            flow.close()
        }

    @Test
    fun aKeptCodeIsDroppedWhenTheAttemptFails() =
        runTest {
            val flow = started()
            flow.typed("ABCDEFGH")
            linking.window.fail(WatchAttemptFailure.LOST)
            runCurrent()

            val answer = async { linking.ask(WatchProofKind.CODE) }
            runCurrent()
            assertFalse(answer.isCompleted)
            flow.close()
        }

    @Test
    fun aLateAskFromAnEarlierWindowLeavesTheLiveOneWaiting() =
        runTest {
            val flow = started()
            val earlier = linking.answer
            flow.start()
            runCurrent()
            val live = async { linking.ask(WatchProofKind.QR_CODE) }
            runCurrent()

            assertNull(earlier(WatchProofKind.QR_CODE, 0))
            assertFalse(live.isCompleted)
            flow.scanned("tandemlink:1.a")
            assertEquals("tandemlink:1.a", live.await())
        }

    @Test
    fun aQrCodeFromAFailedAttemptIsNeverHandedOverAgain() =
        runTest {
            val flow = started()
            val first = async { linking.ask(WatchProofKind.QR_CODE) }
            runCurrent()
            flow.scanned("tandemlink:1.a")
            assertEquals("tandemlink:1.a", first.await())
            linking.window.fail(WatchAttemptFailure.LOST)
            runCurrent()

            flow.scanned("tandemlink:1.a")
            assertEquals(LinkStage.WAITING, flow.state.value.stage)
            val second = async { linking.ask(WatchProofKind.QR_CODE) }
            runCurrent()
            flow.scanned("tandemlink:1.a")
            assertFalse(second.isCompleted)
            assertEquals(LinkStage.WAITING, flow.state.value.stage)

            flow.scanned("tandemlink:2.b")
            assertEquals("tandemlink:2.b", second.await())
        }

    @Test
    fun closingTurnsDownAnAttemptStillWaiting() =
        runTest {
            val flow = started()
            val answer = async { linking.ask(WatchProofKind.CODE) }
            runCurrent()

            flow.close()

            assertNull(answer.await())
            assertNull(linking.ask(WatchProofKind.CODE))
        }

    @Test
    fun linkingAndTooManyAttemptsEndTheFlowForGood() =
        runTest {
            val flow = started()

            linking.window.status.value = WatchWindowStatus.LINKING
            runCurrent()
            assertEquals(LinkStage.CHECKING, flow.state.value.stage)
            linking.window.status.value = WatchWindowStatus.LINKED
            runCurrent()
            assertEquals(LinkStage.LINKED, flow.state.value.stage)

            flow.start()
            runCurrent()
            linking.window.status.value = WatchWindowStatus.TOO_MANY_ATTEMPTS
            linking.window.fail(WatchAttemptFailure.WRONG_CODE)
            runCurrent()
            assertEquals(LinkStage.TOO_MANY_ATTEMPTS, flow.state.value.stage)
            assertEquals(2, linking.windows.size)
            assertTrue(linking.windows.first().closed)
        }

    @Test
    fun startingAgainKeepsTheChosenModeAndClosingClosesTheWindow() =
        runTest {
            val flow = started()
            flow.useMode(WatchProofKind.CODE)

            flow.start()
            runCurrent()

            assertEquals(LinkFlowState(mode = WatchProofKind.CODE), flow.state.value)
            flow.close()
            assertTrue(linking.window.closed)
        }

    @Test
    fun aWatchThatNeverAsksGetsAHintButOneThatAskedDoesNot() =
        runTest {
            val flow = started()
            advanceTimeBy(SLOW_MS + 1)
            assertTrue(flow.state.value.slow)

            flow.start()
            runCurrent()
            assertFalse(flow.state.value.slow)
            backgroundScope.async { linking.ask(WatchProofKind.QR_CODE) }
            runCurrent()
            advanceTimeBy(SLOW_MS + 1)
            assertFalse(flow.state.value.slow)
            flow.close()
        }

    @Test
    fun onlyARefusalAndroidWontAskAgainSendsToAppInfo() {
        assertFalse(refusedForGood(allowed = false, dialogShown = true, rationaleBefore = false, rationaleAfter = false))
        assertFalse(refusedForGood(allowed = false, dialogShown = true, rationaleBefore = false, rationaleAfter = true))
        assertFalse(refusedForGood(allowed = false, dialogShown = true, rationaleBefore = true, rationaleAfter = true))
        assertTrue(refusedForGood(allowed = false, dialogShown = true, rationaleBefore = true, rationaleAfter = false))
        assertTrue(refusedForGood(allowed = false, dialogShown = false, rationaleBefore = false, rationaleAfter = false))
        assertFalse(refusedForGood(allowed = true, dialogShown = false, rationaleBefore = false, rationaleAfter = false))
    }

    @Test
    fun theListCatchesUpOnItsOwnWhileAWatchIsWaitingToConnectOrToHearItWasUnlinked() =
        runTest {
            val waiting = WatchListing("link-1", "Watch", 1_000L, null)
            linking.listed = listOf(waiting)
            val watches = LinkedWatches(linking)
            watches.load()
            backgroundScope.launch { watches.refreshWhileWaiting() }
            runCurrent()

            linking.listed = listOf(waiting.copy(lastConnectedAtEpochMs = 2_000L, unlinking = true))
            advanceTimeBy(WATCH_LIST_REFRESH_MILLIS + 1)
            runCurrent()
            assertEquals(LinkedWatchesState.Loaded(linking.listed.orEmpty()), watches.state)

            linking.listed = emptyList()
            advanceTimeBy(WATCH_LIST_REFRESH_MILLIS + 1)
            runCurrent()
            assertEquals(LinkedWatchesState.Loaded(emptyList()), watches.state)

            linking.listed = listOf(waiting.copy(lastConnectedAtEpochMs = 2_000L))
            advanceTimeBy(WATCH_LIST_REFRESH_MILLIS + 1)
            runCurrent()
            assertEquals(LinkedWatchesState.Loaded(emptyList()), watches.state)
        }

    @Test
    fun aFailedReadKeepsTheListAndIsTriedAgainAndTheRefreshEndsAfterItsWindow() =
        runTest {
            val waiting = WatchListing("link-1", "Watch", 1_000L, null)
            linking.listed = listOf(waiting)
            val watches = LinkedWatches(linking)
            watches.load()
            val refreshing = backgroundScope.launch { watches.refreshWhileWaiting() }
            runCurrent()

            linking.listed = null
            advanceTimeBy(WATCH_LIST_REFRESH_MILLIS + 1)
            runCurrent()
            assertEquals(LinkedWatchesState.Loaded(listOf(waiting)), watches.state)

            linking.listed = listOf(waiting.copy(lastConnectedAtEpochMs = 2_000L))
            advanceTimeBy(WATCH_LIST_REFRESH_MILLIS + 1)
            runCurrent()
            assertEquals(LinkedWatchesState.Loaded(linking.listed.orEmpty()), watches.state)

            linking.listed = listOf(waiting)
            advanceTimeBy(WATCH_LIST_REFRESH_WINDOW_MILLIS)
            runCurrent()
            assertTrue(refreshing.isCompleted)
        }

    @Test
    fun aWatchThatNeverConnectsIsNotReadForever() =
        runTest {
            linking.listed = listOf(WatchListing("link-1", "Watch", 1_000L, null))
            val watches = LinkedWatches(linking)
            watches.load()
            val refreshing = backgroundScope.launch { watches.refreshWhileWaiting() }

            advanceTimeBy(WATCH_LIST_REFRESH_WINDOW_MILLIS + 1)
            runCurrent()

            assertTrue(refreshing.isCompleted)
        }

    @Test
    fun theListReadsAgainAfterAnUnlinkAndSaysWhenEitherFails() =
        runTest {
            val watch = WatchListing("link-1", "Watch", 1_000L, null)
            linking.listed = listOf(watch)
            val watches = LinkedWatches(linking)
            assertEquals(LinkedWatchesState.Loading, watches.state)

            watches.load()
            assertEquals(LinkedWatchesState.Loaded(listOf(watch)), watches.state)
            watches.unlink("link-1")
            assertEquals(LinkedWatchesState.Loaded(listOf(watch.copy(unlinking = true))), watches.state)
            watches.forget("link-1")
            assertEquals(LinkedWatchesState.Loaded(emptyList()), watches.state)
            assertFalse(watches.unlinkFailed)

            linking.unlinkWorks = false
            watches.unlink("link-2")
            assertTrue(watches.unlinkFailed)
            watches.forget("link-2")
            assertTrue(watches.unlinkFailed)
            linking.listed = null
            watches.load()
            assertEquals(LinkedWatchesState.Failed, watches.state)
        }
}

private const val SLOW_MS = 20_000L
