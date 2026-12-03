package app.tandemforactual.ui

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.view.WindowCompat
import app.tandemforactual.ui.feature.automation.AutomationSetupContent
import app.tandemforactual.ui.feature.automation.AutomationSetupScreen
import app.tandemforactual.ui.feature.widgets.WidgetSetupContent
import app.tandemforactual.ui.feature.widgets.WidgetSetupScreen
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class SetupScreenSystemBarsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val widgetContent =
        WidgetSetupContent("Account balances", "Pick the accounts to show.", emptyList(), "Nothing to pick", true, emptySet(), "Save")

    private val automationContent = AutomationSetupContent("Add transaction", "Adds a transaction.", emptyList(), emptyMap())

    private fun lightBarsFor(screen: @Composable () -> Unit): Pair<Boolean, Boolean> {
        var activity: Activity? = null
        composeTestRule.setContent {
            val current = LocalActivity.current
            SideEffect { activity = current }
            screen()
        }
        composeTestRule.waitForIdle()
        return composeTestRule.runOnIdle {
            val window = requireNotNull(activity).window
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.isAppearanceLightStatusBars to controller.isAppearanceLightNavigationBars
        }
    }

    @Test
    @Config(qualifiers = "notnight")
    fun widgetSetupUsesLightIconsInTheDarkThemeOnALightPhone() {
        val bars = lightBarsFor { WidgetSetupScreen(mapOf("theme" to "DARK"), widgetContent, {}, {}) }
        assertEquals(false to false, bars)
    }

    @Test
    @Config(qualifiers = "night")
    fun widgetSetupUsesDarkIconsInTheLightThemeOnADarkPhone() {
        val bars = lightBarsFor { WidgetSetupScreen(mapOf("theme" to "LIGHT"), widgetContent, {}, {}) }
        assertEquals(true to true, bars)
    }

    @Test
    @Config(qualifiers = "notnight")
    fun automationSetupUsesLightIconsInPureBlackOnALightPhone() {
        val bars = lightBarsFor { AutomationSetupScreen(mapOf("theme" to "PURE_BLACK"), automationContent, {}, {}) }
        assertEquals(false to false, bars)
    }

    @Test
    @Config(qualifiers = "night")
    fun automationSetupUsesDarkIconsInTheLightThemeOnADarkPhone() {
        val bars = lightBarsFor { AutomationSetupScreen(mapOf("theme" to "LIGHT"), automationContent, {}, {}) }
        assertEquals(true to true, bars)
    }
}
