package app.tandemforactual.android

import android.app.Notification
import android.app.Service
import android.os.Looper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class SignInWaitServiceTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun openingTheSignInPageStartsTheService() {
        startSignInWaitService(context)

        assertEquals(SignInWaitService::class.java.name, shadowOf(context).nextStartedService.component?.className)
    }

    @Test
    fun saysThatItWaitsAndStopsOnceNoSignInDoes() {
        val service = Robolectric.buildService(SignInWaitService::class.java).create().get()

        assertEquals(Service.START_NOT_STICKY, service.onStartCommand(null, 0, 1))
        val notification = shadowOf(service).lastForegroundNotification
        assertEquals("Waiting for you to sign in", notification.extras.getString(Notification.EXTRA_TITLE))
        assertFalse(shadowOf(service).isStoppedBySelf)

        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(shadowOf(service).isStoppedBySelf)
    }
}
