package app.tandemforactual.android.watch

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.os.Looper
import app.tandemforactual.android.WATCH_UNLINK_NOTICE_MS
import app.tandemforactual.ui.core.watch.WatchPairing
import app.tandemforactual.watch.link.LinkCredentials
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class WatchLinkServiceTest {
    private val context = RuntimeEnvironment.getApplication()
    private val work = StandardTestDispatcher()
    private val clock = { work.scheduler.currentTime }
    private val parts = WatchLinkParts(context, MemorySecrets(), Dispatchers.Unconfined, clock) { "Watch $it" }

    @Before
    fun useMemoryLinks() {
        WatchLinkHost.reset(parts, work)
        shadowOf(context).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
    }

    @After
    fun forgetTheHost() {
        WatchLinkHost.reset(null, Dispatchers.IO)
    }

    private fun startService() =
        Robolectric
            .buildService(WatchLinkService::class.java)
            .create()
            .startCommand(0, 1)
            .get()

    private fun settle() = work.scheduler.advanceUntilIdle()

    private fun stopped(): String? = shadowOf(context).nextStoppedService?.component?.className

    private fun started(): String? = shadowOf(context).nextStartedService?.component?.className

    @Test
    fun withNoLinkedWatchItGoesForegroundSilentlyThenStops() {
        val service = startService()

        assertNotNull(shadowOf(service).lastForegroundNotification)
        val channel = context.getSystemService(NotificationManager::class.java).getNotificationChannel("tandem-watch-link")
        assertEquals(NotificationManager.IMPORTANCE_MIN, channel.importance)
        settle()
        assertEquals(WatchLinkService::class.java.name, stopped())
    }

    @Test
    fun itKeepsRunningUntilAnUnlinkedWatchHearsItThenStops() {
        runBlocking { parts.store.store(LinkCredentials("link-1", ByteArray(32))) }
        startService()

        settle()
        assertNull(stopped())

        runBlocking { WatchLinkHost.unlink(context, "link-1") }
        work.scheduler.advanceTimeBy(LISTEN_RETRY_MS)
        work.scheduler.runCurrent()
        assertNull(stopped())
        assertEquals(0, LinkedWatchCount.linked.value)

        runBlocking { parts.store.remove("link-1") }
        WatchLinkHost.stopWhenUnlinked(context)
        work.scheduler.advanceTimeBy(LISTEN_RETRY_MS)
        work.scheduler.runCurrent()

        assertEquals(WatchLinkService::class.java.name, stopped())
    }

    @Test
    fun anUnlinkedWatchThatNeverHearsItIsForgottenWhenTheNoticeRunsOut() {
        runBlocking { parts.store.store(LinkCredentials("link-1", ByteArray(32))) }
        startService()
        settle()

        runBlocking { WatchLinkHost.unlink(context, "link-1") }
        work.scheduler.advanceTimeBy(WATCH_UNLINK_NOTICE_MS - 1)
        work.scheduler.runCurrent()
        assertNull(stopped())
        assertTrue(runBlocking { parts.store.unlinking("link-1") })
        settle()

        assertEquals(WatchLinkService::class.java.name, stopped())
        assertNull(runBlocking { parts.store.key("link-1") })
    }

    @Test
    fun aRestartedProcessStillStopsWhenTheNoticeRunsOut() {
        runBlocking { parts.store.store(LinkCredentials("link-1", ByteArray(32))) }
        runBlocking { WatchLinkHost.unlink(context, "link-1") }
        work.scheduler.advanceTimeBy(WATCH_UNLINK_NOTICE_MS / 2)
        WatchLinkHost.reset(parts, work)

        WatchLinkHost.keepServing(context)
        work.scheduler.runCurrent()
        assertEquals(WatchLinkService::class.java.name, started())
        assertTrue(LinkedWatchCount.onlyUnlinking.value)
        startService()
        work.scheduler.advanceTimeBy(WATCH_UNLINK_NOTICE_MS / 2 - 1)
        work.scheduler.runCurrent()
        assertNull(stopped())
        work.scheduler.advanceTimeBy(1)
        work.scheduler.runCurrent()

        assertEquals(WatchLinkService::class.java.name, stopped())
        assertFalse(LinkedWatchCount.onlyUnlinking.value)
    }

    @Test
    fun theNotificationSaysWhenItOnlyWaitsToTellAnUnlinkedWatch() {
        runBlocking { parts.store.store(LinkCredentials("link-1", ByteArray(32))) }
        val service = startService()
        settle()
        shadowOf(Looper.getMainLooper()).idle()
        val manager = context.getSystemService(NotificationManager::class.java)

        runBlocking { WatchLinkHost.unlink(context, "link-1") }
        work.scheduler.runCurrent()
        shadowOf(Looper.getMainLooper()).idle()

        val shown = shadowOf(manager).allNotifications.single()
        assertEquals("Waiting to tell your watch it was unlinked", shown.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        service.onDestroy()
    }

    @Test
    fun anUnlinkCancelledOnceItIsSavedStillFinishes() {
        val secrets = MemorySecrets()
        val watched = WatchLinkParts(context, secrets, Dispatchers.Unconfined, clock) { "Watch $it" }
        WatchLinkHost.reset(watched, work)
        runBlocking { watched.store.store(LinkCredentials("link-1", ByteArray(32))) }
        WatchLinkHost.recount(context)
        startService()
        settle()
        assertEquals(1, LinkedWatchCount.linked.value)

        lateinit var caller: Job
        secrets.onWrite = { caller.cancel() }
        runBlocking {
            caller = launch { WatchLinkHost.unlink(context, "link-1") }
            caller.join()
        }
        secrets.onWrite = {}
        work.scheduler.runCurrent()

        assertTrue(caller.isCancelled)
        assertTrue(runBlocking { watched.store.unlinking("link-1") })
        assertEquals(0, LinkedWatchCount.linked.value)
        settle()
        assertNull(secrets.value)
        assertEquals(WatchLinkService::class.java.name, stopped())
    }

    @Test
    fun aNewLinkStartsTheServiceAndTellsTheAppAWatchIsLinked() {
        runBlocking { parts.store.store(LinkCredentials("link-1", ByteArray(32))) }

        WatchLinkHost.linked(context)
        settle()

        assertEquals(WatchLinkService::class.java.name, started())
        assertEquals(1, LinkedWatchCount.linked.value)
        assertTrue(WatchPairing.available.value)

        runBlocking { WatchLinkHost.unlink(context, "link-1") }
        work.scheduler.runCurrent()

        assertEquals(0, LinkedWatchCount.linked.value)
        assertFalse(WatchPairing.available.value)
    }

    @Test
    fun resetDropsAPendingStop() {
        WatchLinkHost.stopWhenUnlinked(context)
        WatchLinkHost.reset(parts, work)
        settle()

        assertNull(stopped())
    }

    @Test
    fun pairingKeepsListeningUntilEveryWindowLetsGo() {
        WatchLinkHost.hold(context, WatchLinkHolder.PAIRING)
        WatchLinkHost.hold(context, WatchLinkHolder.PAIRING)

        WatchLinkHost.release(WatchLinkHolder.PAIRING)
        assertTrue(WatchLinkHost.listening)
        WatchLinkHost.release(WatchLinkHolder.PAIRING)
        assertFalse(WatchLinkHost.listening)
    }

    @Test
    fun openingAPairingWindowCutsShortAWaitForBluetooth() {
        var listens = 0
        WatchLinkHost.listen = {
            listens++
            listens == 1 || awaitCancellation()
        }
        WatchLinkHost.hold(context, WatchLinkHolder.FOREGROUND)
        work.scheduler.runCurrent()
        assertEquals(1, listens)

        WatchLinkHost.hold(context, WatchLinkHolder.PAIRING)
        work.scheduler.runCurrent()

        assertEquals(2, listens)
    }

    @Test
    fun aListenerWaitsBeforeTryingAgainOtherwise() {
        var listens = 0
        WatchLinkHost.listen = {
            listens++
            listens == 1 || awaitCancellation()
        }
        WatchLinkHost.hold(context, WatchLinkHolder.FOREGROUND)
        work.scheduler.runCurrent()
        WatchLinkHost.hold(context, WatchLinkHolder.NEARBY_WATCH)
        work.scheduler.runCurrent()
        assertEquals(1, listens)

        work.scheduler.advanceTimeBy(LISTEN_RETRY_MS)
        work.scheduler.runCurrent()
        assertEquals(2, listens)
    }

    @Test
    fun aListenerWithoutTheBluetoothGrantStopsTheService() {
        shadowOf(context).denyPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        runBlocking { parts.store.store(LinkCredentials("link-1", ByteArray(32))) }

        WatchLinkHost.hold(context, WatchLinkHolder.PAIRING)
        settle()

        assertEquals(WatchLinkService::class.java.name, stopped())
    }
}
