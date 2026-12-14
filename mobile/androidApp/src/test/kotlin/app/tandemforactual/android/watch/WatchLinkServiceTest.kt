package app.tandemforactual.android.watch

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import app.tandemforactual.watch.link.LinkCredentials
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class WatchLinkServiceTest {
    private val context = RuntimeEnvironment.getApplication()
    private val parts = WatchLinkParts(context, MemorySecrets()) { "Pixel Watch" }

    @Before
    fun useMemoryLinks() {
        WatchLinkHost.reset(parts)
        shadowOf(context).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
    }

    @After
    fun forgetTheHost() {
        WatchLinkHost.reset(null)
    }

    private fun startService() =
        Robolectric
            .buildService(WatchLinkService::class.java)
            .create()
            .startCommand(0, 1)
            .get()

    private fun stoppedWithin(waitMs: Long): Intent? {
        val deadline = System.currentTimeMillis() + waitMs
        var stopped = shadowOf(context).nextStoppedService
        while (stopped == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(POLL_MS)
            stopped = shadowOf(context).nextStoppedService
        }
        return stopped
    }

    @Test
    fun withNoLinkedWatchItGoesForegroundSilentlyThenStops() {
        val service = startService()

        assertNotNull(shadowOf(service).lastForegroundNotification)
        val channel = context.getSystemService(NotificationManager::class.java).getNotificationChannel("tandem-watch-link")
        assertEquals(NotificationManager.IMPORTANCE_MIN, channel.importance)
        assertEquals(WatchLinkService::class.java.name, stoppedWithin(STOP_WAIT_MS)?.component?.className)
    }

    @Test
    fun itKeepsRunningWhileAWatchIsLinkedAndStopsAfterTheLastUnlink() {
        runBlocking { parts.store.store(LinkCredentials("link-1", ByteArray(32))) }
        startService()

        assertNull(stoppedWithin(STOP_WAIT_MS))

        runBlocking { WatchLinkHost.unlink(context, "link-1") }

        assertEquals(WatchLinkService::class.java.name, stoppedWithin(STOP_WAIT_MS)?.component?.className)
    }

    @Test
    fun aListenerWithoutTheBluetoothGrantStopsTheService() {
        shadowOf(context).denyPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        runBlocking { parts.store.store(LinkCredentials("link-1", ByteArray(32))) }

        WatchLinkHost.hold(context, WatchLinkHolder.PAIRING)

        assertEquals(WatchLinkService::class.java.name, stoppedWithin(STOP_WAIT_MS)?.component?.className)
    }
}

private const val STOP_WAIT_MS = 4_000L
private const val POLL_MS = 20L
