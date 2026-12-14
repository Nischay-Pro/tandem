package app.tandemforactual.watch.link

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class LinkHandshakeTest {
    private suspend fun Rig.failedSession(credentials: LinkCredentials): LinkFailure =
        assertFailsWith<LinkException> { client.connect(credentials) { summary(null) } }.failure

    @Test
    fun aWatchWithTheWrongKeyIsNotLetIn() =
        runTest {
            val rig = Rig(this)
            val credentials = rig.pair()
            rig.outcomes.receive()

            assertEquals(LinkFailure.AUTHENTICATION, rig.failedSession(LinkCredentials(credentials.linkId, ByteArray(KEY_BYTES))))
            assertEquals(LinkFailure.CLOSED, rig.outcomes.receive())
            assertEquals(emptyList(), rig.handler.connected)
        }

    @Test
    fun theHandlerHearsOfEachAuthenticatedSessionBeforeItsRequests() =
        runTest {
            val rig = Rig(this)
            val credentials = rig.pair()

            rig.client.connect(credentials) {
                summary(null)
                assertEquals(listOf(credentials.linkId), rig.handler.connected)
            }
            rig.client.connect(credentials) { summary(null) }

            assertEquals(listOf(credentials.linkId, credentials.linkId), rig.handler.connected)
        }

    @Test
    fun anUnknownLinkIsToldSoWithoutAuthentication() =
        runTest {
            val rig = Rig(this)

            assertEquals(LinkFailure.UNKNOWN_LINK, rig.failedSession(LinkCredentials("ab".repeat(LINK_ID_BYTES), ByteArray(KEY_BYTES))))
            assertEquals(LinkFailure.UNKNOWN_LINK, rig.outcomes.receive())
        }

    @Test
    fun aTamperedReplyMacIsRejectedByTheWatch() =
        runTest {
            val rig = Rig(this, phoneSide = editBody("hello_reply", flip("m")))
            val credentials = rig.pair()
            rig.outcomes.receive()

            assertEquals(LinkFailure.AUTHENTICATION, rig.failedSession(credentials))
        }

    @Test
    fun aTamperedFinishedMacIsRejectedByThePhone() =
        runTest {
            val rig = Rig(this, watchSide = editBody("finished", flip("m")))
            val credentials = rig.pair()
            rig.outcomes.receive()

            assertEquals(LinkFailure.CLOSED, rig.failedSession(credentials))
            assertEquals(LinkFailure.AUTHENTICATION, rig.outcomes.receive())
        }

    @Test
    fun aReplayedHelloAndFinishedFailAgainstAFreshReply() =
        runTest {
            val recorded = mutableListOf<ByteArray>()
            val rig = Rig(this, watchSide = { frame -> frame.also { recorded += it } })
            val credentials = rig.pair()
            rig.outcomes.receive()
            recorded.clear()
            rig.client.connect(credentials) { summary(null) }
            assertEquals(LinkFailure.CLOSED, rig.outcomes.receive())

            val replay = rig.loopback.open()
            replay.output.write(recorded[0])
            replay.output.write(recorded[1])

            assertEquals(LinkFailure.AUTHENTICATION, rig.outcomes.receive())
        }

    @Test
    fun sessionsNegotiateTheirVersionFirst() =
        runTest {
            val credentials = LinkCredentials("ab".repeat(LINK_ID_BYTES), ByteArray(KEY_BYTES))
            val newerWatch = Rig(this, watchVersions = VersionRange(2, 3))
            val newerPhone = Rig(this, phoneVersions = VersionRange(2, 2))

            assertEquals(LinkFailure.UPDATE_PHONE, newerWatch.failedSession(credentials))
            assertEquals(LinkFailure.UPDATE_WATCH, newerPhone.failedSession(credentials))
        }

    @Test
    fun aReplyInAVersionTheWatchNeverOfferedIsMalformed() =
        runTest {
            val rig = Rig(this, phoneSide = editBody("hello_reply") { JsonObject(it + ("v" to JsonPrimitive(7))) })
            val credentials = rig.pair()

            assertEquals(LinkFailure.MALFORMED, rig.failedSession(credentials))
        }

    @Test
    fun aSilentPhoneOrWatchTimesOutTheHandshake() =
        runTest {
            val rig = Rig(this)
            val credentials = rig.pair()
            rig.outcomes.receive()
            val silent =
                LinkClient(
                    object : LinkTransport {
                        override suspend fun open(): LinkConnection = EditedConnection(rig.loopback.open()) { ByteArray(0) }
                    },
                    FixedEntropy(5),
                    currentLinkVersions,
                )

            assertEquals(LinkFailure.TIMEOUT, failureAfter(HANDSHAKE_TIMEOUT_MS) { silent.connect(credentials) { summary(null) } })
            assertEquals(LinkFailure.TIMEOUT, rig.outcomes.receive())
        }

    @Test
    fun aWatchThatStopsAfterHelloIsDropped() =
        runTest {
            val rig = Rig(this)
            val credentials = rig.pair()
            rig.outcomes.receive()
            val hello =
                Hello(
                    listOf(1, 1),
                    credentials.linkId,
                    ByteArray(NONCE_BYTES),
                    testKeyPair(ByteArray(32) { 3 }).publicKey,
                    newKemKeyPair(FixedEntropy(nextSeed())).publicKey,
                )
            val connection = rig.loopback.open()
            PlainChannel(connection).send(hello)

            assertIs<HelloReply>(decodeEnvelope(FrameReader(connection.input).read()).message)
            assertEquals(LinkFailure.TIMEOUT, rig.outcomes.receive())
        }

    @Test
    fun theFirstMessageMustOpenPairingOrASession() =
        runTest {
            val rig = Rig(this)
            PlainChannel(rig.loopback.open()).send(Ping)
            assertEquals(LinkFailure.MALFORMED, rig.outcomes.receive())

            rig.loopback.open()
            assertEquals(LinkFailure.TIMEOUT, rig.outcomes.receive())
        }

    @Test
    fun theWatchSkipsUnknownMessagesAndStopsAtAnError() =
        runTest {
            val loopback = LoopbackTransport()
            val watch = PlainChannel(loopback.open())
            val phone = loopback.incoming.receive()
            phone.output.writeFrame("""{"t":"future"}""".encodeToByteArray())
            phone.output.writeFrame(encodeEnvelope(0, Pong))
            phone.output.writeFrame(encodeEnvelope(0, LinkError(ErrorCode.BUSY)))

            assertSame(Pong, watch.expect { it as? Pong })
            assertEquals(LinkFailure.BUSY, assertFailsWith<LinkException> { watch.expect { it } }.failure)
            phone.output.writeFrame(encodeEnvelope(0, Ping))
            assertEquals(LinkFailure.MALFORMED, assertFailsWith<LinkException> { watch.expect { it as? Pong } }.failure)
        }

    @Test
    fun encryptedFramesMustArriveIntactOnceAndInOrder() =
        runTest {
            val pair = SecurePair.open()
            val first = pair.rawToPhone.frame("""{"t":"ping","id":1}""")
            pair.watchConnection.output.write(first)
            assertEquals(1, pair.phone.receive().id)

            pair.watchConnection.output.write(first)
            assertEquals(LinkFailure.AUTHENTICATION, assertFailsWith<LinkException> { pair.phone.receive() }.failure)

            val reordered = SecurePair.open()
            val early = reordered.rawToPhone.frame("""{"t":"ping","id":1}""")
            val late = reordered.rawToPhone.frame("""{"t":"ping","id":2}""")
            reordered.watchConnection.output.write(late)
            reordered.watchConnection.output.write(early)
            assertEquals(LinkFailure.AUTHENTICATION, assertFailsWith<LinkException> { reordered.phone.receive() }.failure)

            val flipped = SecurePair.open()
            val frame = flipped.rawToPhone.frame("""{"t":"ping"}""")
            frame[frame.size - 1] = (frame[frame.size - 1] + 1).toByte()
            flipped.watchConnection.output.write(frame)
            assertEquals(LinkFailure.AUTHENTICATION, assertFailsWith<LinkException> { flipped.phone.receive() }.failure)

            val gap = SecurePair.open()
            gap.watchConnection.output.write(gap.rawToPhone.frame("""{"t":"ping"}""", at = 2))
            assertEquals(LinkFailure.AUTHENTICATION, assertFailsWith<LinkException> { gap.phone.receive() }.failure)
        }

    @Test
    fun eachDirectionHasItsOwnKeyAndNonces() =
        runTest {
            val pair = SecurePair.open()
            pair.watch.send(4, Ping)
            pair.phone.send(4, Pong)

            assertSame(Ping, pair.phone.receive().message)
            assertSame(Pong, pair.watch.receive().message)
        }

    @Test
    fun aPairingThatStopsAfterTheOfferTimesOut() =
        runTest {
            val rig = Rig(this)
            rig.server.openPairing { awaitCancellation() }
            PlainChannel(
                rig.loopback.open(),
            ).send(PairHello(listOf(1, 1), ByteArray(SHA256_BYTES), PairingMethod.QR_CODE, ByteArray(KEM_PUBLIC_KEY_BYTES)))

            assertEquals(LinkFailure.TIMEOUT, rig.outcomes.receive())
        }
}
