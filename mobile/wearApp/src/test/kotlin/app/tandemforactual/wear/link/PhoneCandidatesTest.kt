package app.tandemforactual.wear.link

import app.tandemforactual.watch.link.LinkConnection
import app.tandemforactual.watch.link.LinkException
import app.tandemforactual.watch.link.LinkFailure
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneCandidatesTest {
    private val connection = SocketConnection(Closeable {}, ByteArrayInputStream(ByteArray(0)), ByteArrayOutputStream())

    @Test
    fun theLastPhoneComesFirstAndTheOthersTakeTurns() {
        val others = listOf("b", "c", "d")

        assertEquals(listOf("a", "b", "c", "d"), attemptOrder("a", others, 0))
        assertEquals(listOf("a", "c", "d", "b"), attemptOrder("a", others, 1))
        assertEquals(listOf("d", "b", "c"), attemptOrder(null, others, 5))
        assertEquals(listOf("a"), attemptOrder("a", emptyList(), 3))
    }

    @Test
    fun aPhoneThatIsAwayGetsOnlyItsShareOfTheTime() =
        runTest {
            val tried = mutableListOf<String>()

            val reached =
                firstReached(listOf("away", "here"), 3_000) { phone ->
                    tried += phone
                    if (phone == "away") awaitCancellation()
                    connection
                }

            assertSame(connection, reached)
            assertEquals(listOf("away", "here"), tried)
        }

    @Test
    fun aSinglePhoneHasAllTheTimeTheLinkAllows() =
        runTest {
            val reached =
                firstReached(listOf("slow"), 3_000) {
                    delay(5_000)
                    connection
                }

            assertSame(connection, reached)
        }

    @Test(timeout = 10_000)
    fun aPhoneStillConnectingAtItsTimeIsClosedAndTheNextOneTried() =
        runBlocking {
            val tried = mutableListOf<String>()
            ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
                val stuck = Socket(server.inetAddress, server.localPort)

                val reached =
                    firstReached(listOf("stuck", "here"), 50) { phone ->
                        tried += phone
                        if (phone == "stuck") blockingOn(stuck) { stuck.getInputStream().read() }
                        connection
                    }

                assertSame(connection, reached)
                assertEquals(listOf("stuck", "here"), tried)
                assertTrue(stuck.isClosed)
            }
        }

    @Test
    fun aConnectionThatOpensAsTheCallerGivesUpIsClosed() =
        runBlocking(Dispatchers.Default) {
            val closed = AtomicBoolean(false)
            val late = SocketConnection(Closeable { closed.set(true) }, ByteArrayInputStream(ByteArray(0)), ByteArrayOutputStream())
            val connecting = CompletableDeferred<Unit>()
            val answer = CountDownLatch(1)

            val caller =
                launch {
                    firstReached(listOf("late", "other"), 10_000) {
                        connecting.complete(Unit)
                        answer.await()
                        late
                    }
                }
            connecting.await()
            caller.cancel()
            answer.countDown()
            caller.join()

            assertTrue(closed.get())
        }

    @Test
    fun noPhoneReachedIsAClosedLink() =
        runTest {
            assertEquals(
                LinkFailure.CLOSED,
                failureOf { firstReached(listOf("a", "b"), 3_000) { throw LinkException(LinkFailure.CLOSED, null) } },
            )
            assertEquals(LinkFailure.CLOSED, failureOf { firstReached(emptyList<String>(), 3_000) { connection } })
        }

    private suspend fun failureOf(block: suspend () -> LinkConnection): LinkFailure? =
        try {
            block()
            null
        } catch (error: LinkException) {
            error.failure
        }
}
