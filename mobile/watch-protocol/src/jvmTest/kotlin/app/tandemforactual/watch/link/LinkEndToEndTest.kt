package app.tandemforactual.watch.link

import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.watch.WatchQuickAddStatus
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

class LinkEndToEndTest {
    private val entry = WatchQuickAdd("entry-1", -1_250, "category", "Café", 42)

    @Test
    fun aPairedWatchPullsTheSummaryAndAddsOnce() =
        runTest {
            val rig = Rig(this)
            val credentials = rig.pair()

            rig.client.connect(credentials) {
                val first = assertIs<SummaryReply.Changed>(summary(null))
                assertEquals("Home", first.summary?.budgetName)
                assertSame(SummaryReply.Unchanged, summary(first.tag))
                assertEquals(WatchQuickAddStatus.ADDED, quickAdd(entry).status)
                assertEquals(WatchQuickAddStatus.REPEATED, quickAdd(entry).status)
                rig.handler.summary = null
                val cleared = assertIs<SummaryReply.Changed>(summary(first.tag))
                assertNull(cleared.summary)
                assertSame(SummaryReply.Unchanged, summary(cleared.tag))
            }
            assertEquals(listOf("entry-1", "entry-1"), rig.handler.added)
        }

    @Test
    fun aPhoneWithNothingNewLetsTheWatchKeepWhatItShowsAndStillTakesQuickAdds() =
        runTest {
            val rig = Rig(this)
            val credentials = rig.pair()
            rig.handler.keepsShown = true

            rig.client.connect(credentials) {
                assertSame(SummaryReply.Unchanged, summary(null))
                assertEquals(WatchQuickAddStatus.ADDED, quickAdd(entry).status)
            }
            assertEquals(listOf("entry-1"), rig.handler.added)
        }

    @Test
    fun aSubscribedWatchHearsNothingUntilThePhoneHasSomethingToShow() =
        runTest {
            val rig = Rig(this)
            val credentials = rig.pair()
            rig.handler.keepsShown = true
            val replies = mutableListOf<SummaryReply>()

            rig.client.connect(credentials) {
                subscribe(null).take(2).collect { reply ->
                    replies += reply
                    rig.server.summaryChanged()
                    delay(1)
                    rig.handler.keepsShown = false
                    rig.server.summaryChanged()
                }
            }

            assertSame(SummaryReply.Unchanged, replies.first())
            assertEquals("Home", assertIs<SummaryReply.Changed>(replies.last()).summary?.budgetName)
        }

    @Test
    fun pushesSkipUnchangedSummariesAndPingsKeepTheLinkOpen() =
        runTest {
            val rig = Rig(this)
            val credentials = rig.pair()
            val names = mutableListOf<String?>()

            rig.client.connect(credentials) {
                subscribe(null).take(2).collect { reply ->
                    names += assertIs<SummaryReply.Changed>(reply).summary?.budgetName
                    if (names.size == 1) {
                        delay(PING_INTERVAL_MS * 3)
                        rig.server.summaryChanged()
                        delay(1)
                        rig.handler.summary = summaryNamed("Trip")
                        rig.server.summaryChanged()
                    }
                }
            }

            assertEquals(listOf<String?>("Home", "Trip"), names)
        }

    @Test
    fun aWatchCanUnlinkItself() =
        runTest {
            val rig = Rig(this)
            val credentials = rig.pair()
            rig.outcomes.receive()

            rig.client.connect(credentials) { unlink() }

            assertEquals(listOf(credentials.linkId), rig.handler.unlinked)
            assertNull(rig.outcomes.receive())
        }

    @Test
    fun aPhoneUnlinkReachesASubscribedWatch() =
        runTest {
            val rig = Rig(this)
            val credentials = rig.pair()
            assertNull(rig.outcomes.receive())

            val failure =
                assertFailsWith<LinkException> {
                    rig.client.connect(credentials) {
                        subscribe(null).collect {
                            rig.server.unlinked("ab".repeat(LINK_ID_BYTES))
                            rig.server.unlinked(credentials.linkId)
                        }
                    }
                }.failure

            assertEquals(LinkFailure.UNLINKED, failure)
            assertEquals(LinkFailure.UNLINKED, rig.outcomes.receive())
            assertEquals(listOf(credentials.linkId), rig.handler.unlinked)
        }

    @Test
    fun aWatchThePhoneUnlinkedHearsItWhenItNextConnectsAndNothingItSendsIsAdded() =
        runTest {
            val rig = Rig(this)
            val credentials = rig.pair()
            rig.outcomes.receive()
            rig.keys.unlinking += credentials.linkId
            rig.server.unlinked(credentials.linkId)

            val failure = assertFailsWith<LinkException> { rig.client.connect(credentials) { quickAdd(entry) } }.failure

            assertEquals(LinkFailure.UNLINKED, failure)
            assertEquals(LinkFailure.UNLINKED, rig.outcomes.receive())
            assertEquals(listOf(credentials.linkId), rig.handler.unlinked)
            assertTrue(rig.handler.added.isEmpty())
            assertTrue(rig.handler.connected.isEmpty())
        }

    @Test
    fun aWatchThatNeverAcknowledgesKeepsItsKeyForTheNextTry() =
        runTest {
            val rig = Rig(this)
            val credentials = rig.pair()
            rig.outcomes.receive()
            rig.keys.unlinking += credentials.linkId
            val loopback = LoopbackTransport()

            suspend fun told(hangUp: Boolean): LinkFailure? {
                val phone = async { rig.server.serve(loopback.incoming.receive()) }
                val watch = loopback.open()
                val channel = watchHandshake(PlainChannel(watch), credentials, FixedEntropy(nextSeed()), currentLinkVersions)
                assertSame(Unlink, channel.receive().message)
                if (hangUp) watch.close()
                return phone.await().also { watch.close() }
            }

            assertEquals(LinkFailure.CLOSED, told(hangUp = true))
            assertEquals(LinkFailure.TIMEOUT, told(hangUp = false))
            assertTrue(rig.handler.unlinked.isEmpty())
        }

    @Test
    fun aQuickAddFromAWatchUnlinkedMidSessionIsNotAdded() =
        runTest {
            val rig = Rig(this)
            val credentials = rig.pair()
            rig.outcomes.receive()

            val failure =
                assertFailsWith<LinkException> {
                    rig.client.connect(credentials) {
                        summary(null)
                        rig.keys.unlinking += credentials.linkId
                        quickAdd(entry)
                    }
                }.failure

            assertEquals(LinkFailure.UNLINKED, failure)
            assertEquals(LinkFailure.UNLINKED, rig.outcomes.receive())
            assertTrue(rig.handler.added.isEmpty())
            assertEquals(listOf(credentials.linkId), rig.handler.unlinked)
        }

    @Test
    fun slowAnswersTimeOut() =
        runTest {
            val rig = Rig(this)
            val credentials = rig.pair()
            rig.handler.hangSummary = true
            rig.handler.hangQuickAdd = true

            assertEquals(LinkFailure.TIMEOUT, failureAfter(SUMMARY_TIMEOUT_MS) { rig.client.connect(credentials) { summary(null) } })
            assertEquals(LinkFailure.TIMEOUT, failureAfter(QUICK_ADD_TIMEOUT_MS) { rig.client.connect(credentials) { quickAdd(entry) } })
        }

    @Test
    fun aPhoneThatNeverAnswersTimesOutTheConnect() =
        runTest {
            val unreachable =
                LinkClient(
                    object : LinkTransport {
                        override suspend fun open(): LinkConnection = kotlinx.coroutines.awaitCancellation()
                    },
                    FixedEntropy(nextSeed()),
                    currentLinkVersions,
                )

            assertEquals(LinkFailure.TIMEOUT, failureAfter(CONNECT_TIMEOUT_MS) { unreachable.pair(PairingMethod.QR_CODE) {} })
        }

    @Test
    fun anIdleUnsubscribedWatchIsDropped() =
        runTest {
            val rig = Rig(this)
            val credentials = rig.pair()
            rig.outcomes.receive()

            val failure =
                failureAfter(IDLE_TIMEOUT_MS) {
                    rig.client.connect(credentials) { delay(IDLE_TIMEOUT_MS * 2) }
                }

            assertEquals(LinkFailure.CLOSED, failure)
            assertEquals(LinkFailure.TIMEOUT, rig.outcomes.receive())
        }

    @Test
    fun watchesPairedEitherWayConnectThroughTheServer() =
        runTest {
            withContext(Dispatchers.Default) {
                val loopback = LoopbackTransport()
                val keys = MemoryKeys()
                val server = LinkServer(FakeHandler(), keys, SystemLinkEntropy, currentLinkVersions)
                val client = LinkClient(loopback, SystemLinkEntropy, currentLinkVersions)
                val relay = Relay()
                val serving = launch { server.accept(loopback.incoming) }

                PairingMethod.entries.forEach { method ->
                    val window = server.openPairing(relay::proof)
                    val credentials = client.pair(method, relay::show)
                    val tags = List(2) { client.connect(credentials) { assertIs<SummaryReply.Changed>(summary(null)).tag } }

                    assertEquals(PairingStatus.LINKED, window.status.value)
                    assertContentEquals(tags[0], tags[1])
                    assertContentEquals(credentials.key, keys.stored.getValue(credentials.linkId))
                }
                serving.cancel()
                assertEquals(PairingMethod.entries.toList(), relay.methods.toList())
                assertEquals(2, keys.stored.size)
            }
        }
}
