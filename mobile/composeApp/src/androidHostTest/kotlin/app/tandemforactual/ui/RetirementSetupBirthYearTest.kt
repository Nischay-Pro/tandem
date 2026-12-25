package app.tandemforactual.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.regions.us.retirement.ira.Ira
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.retirement.RetirementSetupScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RetirementSetupBirthYearTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
    private val observing = databases.scope()
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private var backs = 0
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = { backs++ }, backToList = {})

    private fun openAboutYou() {
        val profiles = listOf(RetirementProfile(Ira.id))
        with(session.planning) { observing.observe(BUDGET) }
        runBlocking {
            session.planning.saveRetirementSetup(BUDGET, listOf("US"), profiles, null)
            withTimeout(5_000) { while (session.planning.retirementProfiles.toSet() != profiles.toSet()) delay(10) }
        }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                RetirementSetupScreen(state, navigation, session, emptyList())
            }
        }
        composeTestRule.onNodeWithText("Continue").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Continue").performClick()
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasContentDescription("Year you were born:", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun finishWithABirthYearOutOfRangeStaysOnTheStepAndSaysWhy() {
        openAboutYou()
        composeTestRule.pressNumber("Year you were born", "1860")

        composeTestRule.onNodeWithText("Finish").performClick()
        composeTestRule.waitForIdle()

        assertEquals(0, backs)
        composeTestRule.onNodeWithText("Enter a year from 1900 to", substring = true).assertExists()
    }

    @Test
    fun finishWithoutABirthYearStillCompletesTheSetup() {
        openAboutYou()

        composeTestRule.onNodeWithText("Finish").performClick()

        composeTestRule.waitUntil(5_000) { backs == 1 }
    }

    @Test
    fun theLastTaxStatusOptionScrollsClearOfTheButtonsWhileTheKeypadIsOpen() {
        openAboutYou()
        composeTestRule.pressNumber("Year you were born", "19")

        composeTestRule.onNode(hasText("Married filing separately")).performScrollTo().assertIsDisplayed()

        val option = composeTestRule.onNodeWithText("Married filing separately").getUnclippedBoundsInRoot()
        val finish = composeTestRule.onNodeWithText("Finish").getUnclippedBoundsInRoot()
        assertTrue(option.bottom <= finish.top, "the option ends at ${option.bottom} but Finish starts at ${finish.top}")
    }
}
