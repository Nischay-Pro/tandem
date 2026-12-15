package app.tandemforactual.watch.link

import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.watch.WatchQuickAddResult
import app.tandemforactual.watch.WatchQuickAddStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

class LinkSessionTest {
    private val entry = WatchQuickAdd("entry-1", -1_250, null, null, 42)

    @Test
    fun theWatchIgnoresWhatItDoesNotKnowOrDidNotAskFor() =
        runTest {
            val pair = SecurePair.open()
            val session = LinkSession(pair.watch)
            val reader = launch { session.read() }
            val answer = async { session.summary(null) }

            val request = pair.phone.receive()
            assertIs<SummaryRequest>(request.message)
            pair.rawToWatch.send("""{"t":"future","id":${request.id}}""")
            pair.rawToWatch.send(99, Pong)
            pair.rawToWatch.send(0, Summary(null, ByteArray(KEY_BYTES)))
            pair.rawToWatch.send(request.id, NotModified)

            assertSame(SummaryReply.Unchanged, answer.await())
            reader.cancel()
        }

    @Test
    fun answersOfTheWrongKindAreMalformed() =
        runTest {
            val pair = SecurePair.open()
            val session = LinkSession(pair.watch)
            val reader = launch { session.read() }
            val summary = async { assertFailsWith<LinkException> { session.summary(null) }.failure }
            pair.rawToWatch.send(pair.phone.receive().id, Pong)
            val added = async { assertFailsWith<LinkException> { session.quickAdd(entry) }.failure }
            pair.rawToWatch.send(pair.phone.receive().id, Pong)

            assertEquals(LinkFailure.MALFORMED, summary.await())
            assertEquals(LinkFailure.MALFORMED, added.await())
            reader.cancel()
        }

    @Test
    fun theWatchNoticesAMissingPong() =
        runTest {
            val pair = SecurePair.open()
            val session = LinkSession(pair.watch)
            val reader = launch { session.read() }
            val pushes = async { session.subscribe(null).first() }
            val subscribe = pair.phone.receive()
            pair.rawToWatch.send(subscribe.id, Summary(null, ByteArray(KEY_BYTES)))
            assertNull(assertIs<SummaryReply.Changed>(pushes.await()).summary)

            val ping = async { assertFailsWith<LinkException> { session.subscribe(null).collect { } }.failure }
            pair.rawToWatch.send(pair.phone.receive().id, NotModified)
            assertSame(Ping, pair.phone.receive().message)

            assertEquals(LinkFailure.TIMEOUT, ping.await())
            reader.cancel()
        }

    @Test
    fun thePhoneIgnoresWhatItDoesNotKnowOrDoesNotServe() =
        runTest {
            val pair = SecurePair.open()
            val handler = FakeHandler()
            val events = MutableSharedFlow<ServerEvent>()
            val served = launch { ServerSession(pair.phone, "ab".repeat(LINK_ID_BYTES), handler, MemoryKeys(), events).run() }

            pair.rawToPhone.send("""{"t":"future","id":1}""")
            pair.rawToPhone.send(2, PairConfirm(ByteArray(KEY_BYTES)))
            pair.rawToPhone.send(3, QuickAdd(entry))
            val answer = pair.watch.receive()

            assertEquals(3, answer.id)
            assertEquals(WatchQuickAddResult("entry-1", WatchQuickAddStatus.ADDED), assertIs<QuickAddResult>(answer.message).result)
            events.emit(ServerEvent.SummaryChanged)
            pair.rawToPhone.send(4, Unlink)
            assertSame(Unlink, pair.watch.receive().message)
            served.join()
        }

    @Test
    fun aSubscribedWatchThatGoesSilentIsDropped() =
        runTest {
            val pair = SecurePair.open()
            val session = ServerSession(pair.phone, "ab".repeat(LINK_ID_BYTES), FakeHandler(), MemoryKeys(), MutableSharedFlow())
            pair.rawToPhone.send(1, Subscribe(null))

            assertEquals(
                LinkFailure.TIMEOUT,
                failureAfter(SUBSCRIBED_IDLE_TIMEOUT_MS) { session.run() },
            )
            assertIs<Summary>(pair.watch.receive().message)
        }
}
