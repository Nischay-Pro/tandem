package app.tandemforactual.ui.app

import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** On ordinary phones at default and enlarged text, every screen shows its text whole and keeps it inside its card. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhoneTextFitSweepTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    @Config(qualifiers = WindowPresets.SMALL_PHONE)
    fun smallPhone() = composeTestRule.sweepRoutes(fontScale = 1f, strictText = true)

    @Test
    @Config(qualifiers = WindowPresets.SMALL_PHONE)
    fun smallPhoneLargeText() = composeTestRule.sweepRoutes(fontScale = LARGE_TEXT, strictText = true)

    @Test
    @Config(qualifiers = WindowPresets.SMALL_PHONE)
    fun smallPhoneLargestText() = composeTestRule.sweepRoutes(fontScale = LARGEST_TEXT, strictText = true)

    @Test
    @Config(qualifiers = WindowPresets.PHONE)
    fun phone() = composeTestRule.sweepRoutes(fontScale = 1f, strictText = true)

    @Test
    @Config(qualifiers = WindowPresets.PHONE)
    fun phoneLargestText() = composeTestRule.sweepRoutes(fontScale = LARGEST_TEXT, strictText = true)

    @Test
    @Config(qualifiers = WindowPresets.PHONE)
    fun phoneLargeText() = composeTestRule.sweepRoutes(fontScale = LARGE_TEXT, strictText = true)
}

private const val LARGE_TEXT = 1.3f
internal const val LARGEST_TEXT = 2f
