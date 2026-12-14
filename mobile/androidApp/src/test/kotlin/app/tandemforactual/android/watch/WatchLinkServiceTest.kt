package app.tandemforactual.android.watch

import android.app.NotificationManager
import android.content.Intent
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class WatchLinkServiceTest {
    private val context = RuntimeEnvironment.getApplication()

    @After
    fun releaseTheListener() {
        WatchLinkHost.release(WatchLinkHolder.FOREGROUND)
        WatchLinkHost.release(WatchLinkHolder.PAIRING)
    }

    private fun awaitStopped(): Intent? {
        val deadline = System.currentTimeMillis() + WAIT_MS
        var stopped = shadowOf(context).nextStoppedService
        while (stopped == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(POLL_MS)
            stopped = shadowOf(context).nextStoppedService
        }
        return stopped
    }

    @Test
    fun withNoLinkedWatchItGoesForegroundSilentlyThenStops() {
        val service =
            Robolectric
                .buildService(WatchLinkService::class.java)
                .create()
                .startCommand(0, 1)
                .get()

        assertNotNull(shadowOf(service).lastForegroundNotification)
        val channel = context.getSystemService(NotificationManager::class.java).getNotificationChannel("tandem-watch-link")
        assertEquals(NotificationManager.IMPORTANCE_MIN, channel.importance)
        assertEquals(WatchLinkService::class.java.name, awaitStopped()?.component?.className)
    }

    @Test
    fun aListenerThatCannotListenStopsTheService() {
        WatchLinkHost.hold(context, WatchLinkHolder.PAIRING)

        assertEquals(WatchLinkService::class.java.name, awaitStopped()?.component?.className)
    }
}

private const val WAIT_MS = 5_000L
private const val POLL_MS = 20L
