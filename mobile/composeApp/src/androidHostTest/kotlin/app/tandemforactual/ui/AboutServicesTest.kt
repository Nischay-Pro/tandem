package app.tandemforactual.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.about.AboutScreen
import app.tandemforactual.ui.feature.about.connectedServices
import kotlin.test.Test
import kotlin.test.assertEquals
import org.jetbrains.compose.resources.stringResource
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AboutServicesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aboutListsEveryServiceTandemConnectsTo() {
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        var services = emptyList<Pair<String, String>>()
        composeTestRule.setContent {
            services = connectedServices.map { stringResource(it.name) to stringResource(it.detail) }
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AboutScreen(null, navigation)
            }
        }

        assertEquals(
            listOf(
                "Your Actual server",
                "Tandem Extension Sync",
                "Frankfurter",
                "Yahoo Finance",
                "CoinLore",
                "Bank websites",
                "Your WebDAV server",
                "Pages in your browser",
            ),
            services.map { it.first },
        )
        composeTestRule.onNodeWithText("Services Tandem connects to").performScrollTo()
        services.forEach { (name, detail) ->
            composeTestRule.onNodeWithText(name).performScrollTo()
            composeTestRule.onNodeWithText(detail).assertExists()
        }
        composeTestRule.onNodeWithText("Only currency codes and dates are sent", substring = true).assertExists()
        composeTestRule.onNodeWithText("nothing about your budget", substring = true).assertExists()
    }
}
