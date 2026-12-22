package app.tandemforactual.android.watch

import app.tandemforactual.watch.WatchQuickAdd
import app.tandemforactual.watch.WatchQuickAddResult
import app.tandemforactual.watch.WatchQuickAddStatus
import app.tandemforactual.watch.WatchState
import app.tandemforactual.watch.WatchSummary
import app.tandemforactual.watch.link.LinkClient
import app.tandemforactual.watch.link.LinkCredentials
import app.tandemforactual.watch.link.LinkException
import app.tandemforactual.watch.link.LinkFailure
import app.tandemforactual.watch.link.LinkServer
import app.tandemforactual.watch.link.LoopbackTransport
import app.tandemforactual.watch.link.PairingMethod
import app.tandemforactual.watch.link.SummaryReply
import app.tandemforactual.watch.link.SystemLinkEntropy
import app.tandemforactual.watch.link.currentLinkVersions
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

private fun summaryNamed(name: String) =
    WatchSummary(version = WatchSummary.VERSION, state = WatchState.VISIBLE, budgetName = name, sentAtEpochMs = 1)

/** A phone serving over loopback with the app's handler, store and link, and a watch to talk to it. */
private class Rig {
    val loopback = LoopbackTransport()
    val secrets = MemorySecrets()
    val store = WatchLinkStore(secrets, { now }, { "Watch $it" }, Dispatchers.Unconfined)
    var refreshes = 0
    var refreshed: WatchSummary? = summaryNamed("Home")
    var refreshPublishes = true
    val added = mutableListOf<String>()
    var unlinkedCalls = 0
    val announced = CompletableDeferred<Unit>()
    val forgotten = CompletableDeferred<Unit>()
    var now = 1_000L
    val link: BluetoothWatchLink = BluetoothWatchLink { server.summaryChanged() }
    val handler =
        BluetoothLinkHandler(
            link,
            store,
            refresh = {
                refreshes++
                if (refreshPublishes) link.publish(refreshed)
            },
            add = { entry ->
                val status = if (entry.entryId in added) WatchQuickAddStatus.REPEATED else WatchQuickAddStatus.ADDED
                added += entry.entryId
                WatchQuickAddResult(entry.entryId, status)
            },
            unlinked = {
                unlinkedCalls++
                forgotten.complete(Unit)
            },
            paired = { announced.complete(Unit) },
        )
    val server = LinkServer(handler, store, SystemLinkEntropy, currentLinkVersions)
    val client = LinkClient(loopback, SystemLinkEntropy, currentLinkVersions)

    suspend fun pair(): LinkCredentials {
        val shown = CompletableDeferred<String>()
        server.openPairing { shown.await() }
        return client.pair(PairingMethod.QR_CODE) { shown.complete(it) }
    }
}

private fun withRig(block: suspend Rig.() -> Unit) =
    runBlocking {
        withTimeout(TEST_TIMEOUT_MS) {
            coroutineScope {
                val rig = Rig()
                val serving = launch(Dispatchers.Default) { rig.server.accept(rig.loopback.incoming) }
                try {
                    rig.block()
                } finally {
                    serving.cancel()
                }
            }
        }
    }

class BluetoothLinkHandlerTest {
    private val entry = WatchQuickAdd("entry-1", -1_250, createdAtEpochMs = 0)

    @Test
    fun pairingStoresTheLinkUnderItsNameAndAnnouncesIt() =
        withRig {
            val credentials = pair()

            announced.await()
            assertEquals(listOf(credentials.linkId), store.watches().map { it.linkId })
            assertEquals("Watch 1", store.watches().single().name)
        }

    @Test
    fun aPublishedSummaryIsServedFromMemory() =
        withRig {
            val credentials = pair()
            link.publish(summaryNamed("Trip"))

            val reply = client.connect(credentials) { summary(null) }

            assertEquals("Trip", (reply as SummaryReply.Changed).summary?.budgetName)
            assertEquals(0, refreshes)
        }

    @Test
    fun aFreshProcessRefreshesOnce() =
        withRig {
            val credentials = pair()

            client.connect(credentials) {
                val first = summary(null) as SummaryReply.Changed
                assertEquals("Home", first.summary?.budgetName)
                assertSame(SummaryReply.Unchanged, summary(first.tag))
            }

            assertEquals(1, refreshes)
        }

    @Test
    fun aRefreshThatSendsNothingLetsTheWatchKeepItsNumbersAndStillTakesItsQuickAdds() =
        withRig {
            val credentials = pair()
            refreshPublishes = false

            client.connect(credentials) {
                assertSame(SummaryReply.Unchanged, summary(null))
                assertEquals(WatchQuickAddStatus.ADDED, quickAdd(entry).status)
            }

            assertEquals(listOf("entry-1"), added)
            assertEquals(1, refreshes)
            refreshPublishes = true
            val reply = client.connect(credentials) { summary(null) }
            assertEquals("Home", (reply as SummaryReply.Changed).summary?.budgetName)
        }

    @Test
    fun aClearedSummaryReachesTheWatch() =
        withRig {
            val credentials = pair()
            link.publish(null)

            val reply = client.connect(credentials) { summary(null) }

            assertNull((reply as SummaryReply.Changed).summary)
        }

    @Test
    fun publishingPushesToASubscribedWatch() =
        withRig {
            val credentials = pair()
            link.publish(summaryNamed("Home"))
            val names = mutableListOf<String?>()

            client.connect(credentials) {
                subscribe(null).take(2).collect { reply ->
                    names += (reply as SummaryReply.Changed).summary?.budgetName
                    if (names.size == 1) link.publish(summaryNamed("Trip"))
                }
            }

            assertEquals(listOf<String?>("Home", "Trip"), names)
        }

    @Test
    fun quickAddsReachTheAppOnce() =
        withRig {
            val credentials = pair()

            client.connect(credentials) {
                assertEquals(WatchQuickAddStatus.ADDED, quickAdd(entry).status)
                assertEquals(WatchQuickAddStatus.REPEATED, quickAdd(entry).status)
            }

            assertEquals(listOf("entry-1", "entry-1"), added)
        }

    @Test
    fun aWatchThatUnlinksIsForgotten() =
        withRig {
            val credentials = pair()

            client.connect(credentials) { unlink() }

            assertTrue(store.watches().isEmpty())
            assertNull(secrets.value)
            assertEquals(1, unlinkedCalls)
        }

    @Test
    fun aWatchThePhoneUnlinkedHearsItOnItsNextConnectionAndIsThenForgotten() =
        withRig {
            val credentials = pair()
            store.unlink(credentials.linkId)
            server.unlinked(credentials.linkId)

            val failure =
                try {
                    client.connect(credentials) { quickAdd(entry) }
                    null
                } catch (error: LinkException) {
                    error.failure
                }

            assertEquals(LinkFailure.UNLINKED, failure)
            assertTrue(added.isEmpty())
            forgotten.await()
            assertNull(secrets.value)
            assertEquals(1, unlinkedCalls)
        }

    @Test
    fun anAuthenticatedSessionRecordsTheConnection() =
        withRig {
            val credentials = pair()
            now = 5_000L

            client.connect(credentials) { summary(null) }

            assertEquals(5_000L, store.watches().single().lastConnectedAtEpochMs)
        }

    @Test
    fun aWrongKeyRecordsNothing() =
        withRig {
            val credentials = pair()

            val failure =
                try {
                    client.connect(LinkCredentials(credentials.linkId, ByteArray(32))) { summary(null) }
                    null
                } catch (error: LinkException) {
                    error
                }

            assertNotNull(failure)
            assertNull(store.watches().single().lastConnectedAtEpochMs)
        }

    @Test
    fun aFailedConnectionRecordStillServesTheWatch() =
        withRig {
            val credentials = pair()
            link.publish(summaryNamed("Trip"))

            listOf(IllegalStateException("Could not save device credential"), IOException("keystore unavailable")).forEach { failure ->
                secrets.writeFailure = failure

                val reply = client.connect(credentials) { summary(null) }

                assertEquals("Trip", (reply as SummaryReply.Changed).summary?.budgetName)
            }
        }
}

private const val TEST_TIMEOUT_MS = 30_000L
