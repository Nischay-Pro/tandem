package app.tandemforactual.ui.design.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.core.app.ApplicationProvider
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SystemReduceMotionTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver

    @Test
    fun turningAnimationsOffInTheSystemTakesEffectWhileAPageIsOpen() {
        var reduced = false
        composeTestRule.setContent { reduced = systemReduceMotionEnabled() }
        composeTestRule.waitForIdle()
        assertFalse(reduced)

        setAnimatorScale(0f)
        assertTrue(reduced)

        setAnimatorScale(1f)
        assertFalse(reduced)
    }

    private fun setAnimatorScale(scale: Float) {
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, scale)
        resolver.notifyChange(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), null)
        composeTestRule.waitForIdle()
    }
}
