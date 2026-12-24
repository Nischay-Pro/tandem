package app.tandemforactual.ui.feature.settings

import app.tandemforactual.ui.core.platform.BluetoothState
import app.tandemforactual.ui.core.platform.WatchAttemptFailure
import app.tandemforactual.ui.core.platform.WatchLinkWindow
import app.tandemforactual.ui.core.platform.WatchLinking
import app.tandemforactual.ui.core.platform.WatchListing
import app.tandemforactual.ui.core.platform.WatchProofKind
import app.tandemforactual.ui.core.platform.WatchWindowStatus
import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.watch.WatchQuickAddResult
import app.tandemforactual.watch.link.LinkClient
import app.tandemforactual.watch.link.LinkCredentials
import app.tandemforactual.watch.link.LinkException
import app.tandemforactual.watch.link.LinkFailure
import app.tandemforactual.watch.link.LinkKeyStore
import app.tandemforactual.watch.link.LinkServer
import app.tandemforactual.watch.link.LinkServerHandler
import app.tandemforactual.watch.link.LoopbackTransport
import app.tandemforactual.watch.link.PairingMethod
import app.tandemforactual.watch.link.PairingWindow
import app.tandemforactual.watch.link.SummaryAnswer
import app.tandemforactual.watch.link.SystemLinkEntropy
import app.tandemforactual.watch.link.currentLinkVersions
import app.tandemforactual.watch.link.isPairingQr
import app.tandemforactual.watch.link.pairingCode
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private class MemoryKeyStore : LinkKeyStore {
    val stored = mutableMapOf<String, ByteArray>()

    override suspend fun key(linkId: String): ByteArray? = stored[linkId]

    override suspend fun unlinking(linkId: String): Boolean = false

    override suspend fun store(credentials: LinkCredentials) {
        stored[credentials.linkId] = credentials.key
    }

    override suspend fun discard(linkId: String) {
        stored.remove(linkId)
    }
}

private class QuietHandler : LinkServerHandler {
    override suspend fun summary(): SummaryAnswer = SummaryAnswer.Keep

    override suspend fun quickAdd(entry: WatchQuickAdd): WatchQuickAddResult = error("not used")

    override suspend fun connected(linkId: String) = Unit

    override suspend fun unlink(linkId: String) = Unit

    override fun paired(linkId: String) = Unit
}

/** The phone's real link server behind the screen's [WatchLinking], mapped the way the Android adapter maps it. */
private class ServerLinking(
    private val server: LinkServer,
) : WatchLinking {
    override val canLink = true
    override val linkedCount = MutableStateFlow(0)
    override val bluetooth: Flow<BluetoothState> = MutableStateFlow(BluetoothState.ON)

    override fun turnOnBluetooth() = Unit

    override suspend fun watches(): List<WatchListing>? = emptyList()

    override suspend fun unlink(id: String) = true

    override suspend fun forget(id: String) = true

    override fun proof(
        kind: WatchProofKind,
        text: String,
    ): String? =
        when (kind) {
            WatchProofKind.QR_CODE -> text.takeIf(::isPairingQr)
            WatchProofKind.CODE -> pairingCode(text)
        }

    override fun open(proof: suspend (WatchProofKind, Int) -> String?): WatchLinkWindow {
        lateinit var window: PairingWindow
        val asked = mutableSetOf<Int>()
        window =
            server.openPairing { method ->
                val attempt = window.failures.value.size
                asked += attempt
                proof(if (method == PairingMethod.QR_CODE) WatchProofKind.QR_CODE else WatchProofKind.CODE, attempt)
            }
        return object : WatchLinkWindow {
            override val status: Flow<WatchWindowStatus> = window.status.map { WatchWindowStatus.valueOf(it.name) }
            override val failures: Flow<List<WatchAttemptFailure>> =
                window.failures.map { list ->
                    list.mapIndexed { attempt, failure ->
                        when (failure) {
                            LinkFailure.AUTHENTICATION -> {
                                if (attempt in
                                    asked
                                ) {
                                    WatchAttemptFailure.WRONG_CODE
                                } else {
                                    WatchAttemptFailure.NOT_GENUINE
                                }
                            }

                            LinkFailure.REJECTED -> {
                                WatchAttemptFailure.CANCELLED
                            }

                            else -> {
                                WatchAttemptFailure.LOST
                            }
                        }
                    }
                }

            override fun close() = window.close()
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class WatchLinkJoinedTest {
    private class Watch(
        scope: TestScope,
    ) {
        val loopback = LoopbackTransport()
        val keys = MemoryKeyStore()
        val server = LinkServer(QuietHandler(), keys, SystemLinkEntropy, currentLinkVersions, EmptyCoroutineContext)
        val client = LinkClient(loopback, SystemLinkEntropy, currentLinkVersions, EmptyCoroutineContext)
        val linking = ServerLinking(server)
        val shown = mutableListOf<CompletableDeferred<String>>()

        init {
            scope.backgroundScope.launch { server.accept(loopback.incoming) }
        }

        /** The watch starting one attempt by [method]; the text it shows arrives on the returned list's last entry. */
        fun start(
            scope: TestScope,
            method: PairingMethod,
        ): Deferred<Result<LinkCredentials>> {
            val text = CompletableDeferred<String>()
            shown += text
            return scope.backgroundScope.async {
                try {
                    Result.success(client.pair(method) { text.complete(it) })
                } catch (failed: LinkException) {
                    Result.failure(failed)
                }
            }
        }
    }

    private suspend fun TestScope.settle() {
        repeat(SETTLE_ROUNDS) {
            runCurrent()
            delay(1)
        }
    }

    private suspend fun TestScope.flowFor(watch: Watch): WatchLinkFlow =
        WatchLinkFlow(watch.linking, backgroundScope).also {
            it.start()
            settle()
        }

    private fun Deferred<Result<LinkCredentials>>.failure(): LinkFailure? = (getCompleted().exceptionOrNull() as? LinkException)?.failure

    @Test
    fun aQrCodeScannedWhileTheWatchAsksLinksOnce() =
        runTest {
            val watch = Watch(this)
            val flow = flowFor(watch)
            val attempt = watch.start(this, PairingMethod.QR_CODE)
            settle()
            val text = watch.shown.last().await()

            repeat(REPEATS) { flow.scanned(text) }
            settle()

            assertTrue(attempt.await().isSuccess)
            assertEquals(1, watch.keys.stored.size)
            assertEquals(LinkStage.LINKED, flow.state.value.stage)
        }

    @Test
    fun otherQrCodesAreTurnedDownAndTheRightOneStillLinks() =
        runTest {
            val watch = Watch(this)
            val flow = flowFor(watch)
            val attempt = watch.start(this, PairingMethod.QR_CODE)
            settle()
            val text = watch.shown.last().await()

            listOf("https://example.com/a", "tandem-recovery:ABCD-EFGH", "", "x".repeat(HUGE)).forEach {
                flow.scanned(it)
                settle()
                assertEquals(LinkStage.WAITING, flow.state.value.stage)
            }
            flow.scanned(text)
            settle()

            assertTrue(attempt.await().isSuccess)
        }

    @Test
    fun aQrCodeFromAnEarlierAttemptFailsThatAttemptAndTheNewOneLinks() =
        runTest {
            val watch = Watch(this)
            val flow = flowFor(watch)
            val first = watch.start(this, PairingMethod.QR_CODE)
            settle()
            val old = watch.shown.last().await()
            first.cancel()
            settle()

            val second = watch.start(this, PairingMethod.QR_CODE)
            settle()
            flow.scanned(old)
            settle()
            assertEquals(LinkFailure.CLOSED, second.failure())
            assertEquals(LinkNotice.WRONG_CODE, flow.state.value.notice)

            val third = watch.start(this, PairingMethod.QR_CODE)
            settle()
            flow.scanned(watch.shown.last().await())
            settle()

            assertTrue(third.await().isSuccess)
            assertEquals(1, watch.keys.stored.size)
        }

    @Test
    fun aWatchSwitchedFromQrToTheCodeLinksWithTheTypedCode() =
        runTest {
            val watch = Watch(this)
            val flow = flowFor(watch)
            val qr = watch.start(this, PairingMethod.QR_CODE)
            settle()
            qr.cancel()
            val code = watch.start(this, PairingMethod.TYPED_CODE)
            settle()
            assertEquals(WatchProofKind.CODE, flow.state.value.mode)
            assertEquals(LinkNotice.WATCH_SHOWS_CODE, flow.state.value.notice)

            assertTrue(
                flow.typed(
                    watch.shown
                        .last()
                        .await()
                        .lowercase(),
                ),
            )
            settle()

            assertTrue(code.await().isSuccess)
            assertEquals(LinkStage.LINKED, flow.state.value.stage)
        }

    @Test
    fun aWatchSwitchedFromTheCodeToQrLinksWithTheScannedCode() =
        runTest {
            val watch = Watch(this)
            val flow = flowFor(watch)
            val code = watch.start(this, PairingMethod.TYPED_CODE)
            settle()
            code.cancel()
            val qr = watch.start(this, PairingMethod.QR_CODE)
            settle()
            assertEquals(WatchProofKind.QR_CODE, flow.state.value.mode)
            assertEquals(LinkNotice.WATCH_SHOWS_QR, flow.state.value.notice)

            flow.scanned(watch.shown.last().await())
            settle()

            assertTrue(qr.await().isSuccess)
            assertEquals(LinkStage.LINKED, flow.state.value.stage)
        }

    @Test
    fun aWrongCodeFailsOnceAndTheRightOneLinksStraightAfter() =
        runTest {
            val watch = Watch(this)
            val flow = flowFor(watch)
            val wrong = watch.start(this, PairingMethod.TYPED_CODE)
            settle()
            assertTrue(flow.typed("0123ABCD"))
            settle()
            assertEquals(LinkFailure.CLOSED, wrong.failure())
            assertEquals(LinkNotice.WRONG_CODE, flow.state.value.notice)

            val right = watch.start(this, PairingMethod.TYPED_CODE)
            settle()
            assertTrue(flow.typed(watch.shown.last().await()))
            settle()

            assertTrue(right.await().isSuccess)
        }

    private suspend fun TestScope.linksAfter(failure: suspend (Watch, WatchLinkFlow) -> Unit) {
        val watch = Watch(this)
        val flow = flowFor(watch)
        failure(watch, flow)

        val next = watch.start(this, PairingMethod.TYPED_CODE)
        settle()
        assertTrue(flow.typed(watch.shown.last().await()))
        settle()

        assertTrue(next.await().isSuccess)
        assertEquals(LinkStage.LINKED, flow.state.value.stage)
    }

    @Test
    fun theSameSheetLinksAfterAWrongCode() =
        runTest {
            linksAfter { watch, flow ->
                watch.start(this, PairingMethod.TYPED_CODE)
                settle()
                flow.typed("0123ABCD")
                settle()
            }
        }

    @Test
    fun theSameSheetLinksAfterTheWatchLeftWhileItWasChecked() =
        runTest {
            linksAfter { watch, flow ->
                val left = watch.start(this, PairingMethod.TYPED_CODE)
                settle()
                flow.typed(watch.shown.last().await())
                left.cancel()
                settle()
            }
        }

    @Test
    fun theSameSheetLinksAfterACodeExpired() =
        runTest {
            linksAfter { watch, flow ->
                val expired = watch.start(this, PairingMethod.TYPED_CODE)
                settle()
                delay(EXPIRY_MS)
                settle()
                assertEquals(LinkFailure.TIMEOUT, expired.failure())
                assertEquals(LinkStage.WAITING, flow.state.value.stage)
                assertEquals(LinkNotice.EXPIRED, flow.state.value.notice)
                assertTrue(flow.typed("0123ABCD"))
                assertEquals(LinkNotice.EXPIRED, flow.state.value.notice)
            }
        }

    @Test
    fun aFreshCodeClearsTheExpiredNotice() =
        runTest {
            val watch = Watch(this)
            val flow = flowFor(watch)
            watch.start(this, PairingMethod.TYPED_CODE)
            settle()
            delay(EXPIRY_MS)
            settle()
            assertEquals(LinkNotice.EXPIRED, flow.state.value.notice)

            val again = watch.start(this, PairingMethod.TYPED_CODE)
            settle()
            assertEquals(null, flow.state.value.notice)
            assertTrue(flow.typed(watch.shown.last().await()))
            settle()

            assertTrue(again.await().isSuccess)
        }

    @Test
    fun aFreshAskClearsTheNoticeOfAWrongCode() =
        runTest {
            val watch = Watch(this)
            val flow = flowFor(watch)
            watch.start(this, PairingMethod.TYPED_CODE)
            settle()
            flow.typed("0123ABCD")
            settle()
            assertEquals(LinkNotice.WRONG_CODE, flow.state.value.notice)

            watch.start(this, PairingMethod.TYPED_CODE)
            settle()

            assertEquals(null, flow.state.value.notice)
        }

    @Test
    fun aLinkCheckStartedInTheLastMomentIsLeftToFinish() =
        runTest {
            val watch = Watch(this)
            val flow = flowFor(watch)
            val attempt = watch.start(this, PairingMethod.TYPED_CODE)
            settle()
            val code = watch.shown.last().await()

            delay(LAST_MOMENT_MS)
            assertTrue(flow.typed(code))
            settle()

            assertTrue(attempt.await().isSuccess)
            assertEquals(LinkStage.LINKED, flow.state.value.stage)
        }

    @Test
    fun aQrCodeScannedAfterTheWindowClosedLinksNothing() =
        runTest {
            val watch = Watch(this)
            val flow = flowFor(watch)
            val attempt = watch.start(this, PairingMethod.QR_CODE)
            settle()
            val text = watch.shown.last().await()

            flow.close()
            flow.scanned(text)
            settle()

            assertFailsWith<LinkException> { attempt.await().getOrThrow() }
            assertTrue(watch.keys.stored.isEmpty())
        }

    private companion object {
        const val SETTLE_ROUNDS = 40
        const val REPEATS = 5
        const val HUGE = 100_000
        const val EXPIRY_MS = 64_000L
        const val LAST_MOMENT_MS = 56_900L
    }
}
