package app.tandemforactual.watch.link

import app.tandemforactual.watch.WatchQuickAdd
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

class LinkServerTest {
    private val entry = WatchQuickAdd("entry-1", -1_250, null, null, 42)

    private class Accepting(
        scope: kotlinx.coroutines.test.TestScope,
    ) {
        val loopback = LoopbackTransport()
        val handler = FakeHandler()
        val keys = MemoryKeys()
        val server = LinkServer(handler, keys, FixedEntropy(nextSeed()), currentLinkVersions)
        val client = LinkClient(loopback, FixedEntropy(nextSeed()), currentLinkVersions)
        val relay = Relay()

        suspend fun pair(): LinkCredentials = client.pair(PairingMethod.QR_CODE, relay::show)

        init {
            scope.backgroundScope.launch { server.accept(loopback.incoming) }
        }
    }

    @Test
    fun aFailingHandlerEndsOnlyItsOwnConnection() =
        runTest {
            val rig = Accepting(this)
            rig.server.openPairing(rig.relay::proof)
            val credentials = rig.pair()
            val subscribed = CompletableDeferred<Unit>()
            val other =
                async {
                    rig.client.connect(credentials) {
                        assertIs<SummaryReply.Changed>(summary(null))
                        subscribed.complete(Unit)
                        delay(1_000)
                        assertIs<SummaryReply.Changed>(summary(null))
                    }
                }
            subscribed.await()
            rig.handler.quickAddFailure = IllegalStateException("db down")

            val failure = assertFailsWith<LinkException> { rig.client.connect(credentials) { quickAdd(entry) } }.failure

            assertEquals(LinkFailure.CLOSED, failure)
            assertIs<SummaryReply.Changed>(other.await())
            rig.handler.quickAddFailure = null
            assertEquals(entry.entryId, rig.client.connect(credentials) { quickAdd(entry) }.entryId)
        }

    @Test
    fun failuresAreContainedAndNamed() =
        runTest {
            val rig = Rig(this)
            val credentials = rig.pair()
            rig.outcomes.receive()

            rig.handler.quickAddFailure = IllegalStateException("db down")
            assertFailsWith<LinkException> { rig.client.connect(credentials) { quickAdd(entry) } }
            assertEquals(LinkFailure.PHONE_FAILED, rig.outcomes.receive())

            rig.keys.failure = IOException("keystore locked")
            assertFailsWith<LinkException> { rig.client.connect(credentials) { summary(null) } }
            assertEquals(LinkFailure.CLOSED, rig.outcomes.receive())
        }

    @Test
    fun aTransportErrorCountsAsClosed() =
        runTest {
            val loopback = LoopbackTransport()
            val server = LinkServer(FakeHandler(), MemoryKeys(), FixedEntropy(nextSeed()), currentLinkVersions)
            val watch = loopback.open()
            val phone = loopback.incoming.receive()
            val broken =
                object : LinkConnection {
                    override val input = phone.input
                    override val output =
                        object : LinkOutput {
                            override suspend fun write(bytes: ByteArray) = throw IOException("socket reset")
                        }

                    override fun close() = phone.close()
                }
            PlainChannel(
                watch,
            ).send(PairHello(listOf(1, 1), ByteArray(SHA256_BYTES), PairingMethod.QR_CODE, ByteArray(KEM_PUBLIC_KEY_BYTES)))

            assertEquals(LinkFailure.CLOSED, server.serve(broken))
        }

    @Test
    fun connectionsBeyondTheCapAreToldThePhoneIsBusy() =
        runTest {
            val rig = Accepting(this)
            rig.server.openPairing(rig.relay::proof)
            repeat(MAX_CONNECTIONS) { rig.loopback.open() }
            delay(1)

            assertEquals(LinkFailure.BUSY, assertFailsWith<LinkException> { rig.pair() }.failure)
            delay(HANDSHAKE_TIMEOUT_MS)
            assertEquals(
                KEY_BYTES,
                rig.pair().key.size,
            )
            assertTrue(rig.keys.stored.isNotEmpty())
        }

    @Test
    fun aRefusedConnectionThatSaysNothingIsDropped() =
        runTest {
            val rig = Accepting(this)
            repeat(MAX_CONNECTIONS + 1) { rig.loopback.open() }
            delay(HANDSHAKE_TIMEOUT_MS + 1)

            rig.server.openPairing(rig.relay::proof)
            assertEquals(
                KEY_BYTES,
                rig.pair().key.size,
            )
        }
}
