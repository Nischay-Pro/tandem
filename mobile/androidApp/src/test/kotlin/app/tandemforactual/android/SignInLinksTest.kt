package app.tandemforactual.android

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import androidx.core.net.toUri
import app.tandemforactual.api.client.OPEN_ID_RETURN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class SignInLinksTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun theAddressTandemAsksActualToReturnToOpensTandem() {
        val answer = Intent(Intent.ACTION_VIEW, "$OPEN_ID_RETURN/state/openid-cb?token=none".toUri())

        assertEquals(MainActivity::class.java.name, answer.resolveActivity(context.packageManager)?.className)
        assertFalse(context.anotherAppOpensSignInLinks())
    }

    @Test
    fun anotherAppClaimingSignInLinksIsNoticed() {
        val other = ComponentName("com.example.other", "com.example.other.Links")
        val filter =
            IntentFilter(Intent.ACTION_VIEW).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addCategory(Intent.CATEGORY_BROWSABLE)
                addDataScheme("app.tandemforactual")
            }
        shadowOf(context.packageManager).run {
            addActivityIfNotPresent(other)
            addIntentFilterForActivity(other, filter)
        }

        assertTrue(context.anotherAppOpensSignInLinks())
    }
}
