package app.tandemforactual.ui.feature.settings

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.automation.automationIntro
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_intro
import app.tandemforactual.ui.generated.resources.automation_intro_assistants
import app.tandemforactual.ui.generated.resources.automation_setup_tasker_title
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class AutomationScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(state: AppState) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AutomationScreen(state, TandemMobileSession(TandemApiClient(), null, { 0L }))
            }
        }
    }

    @Test
    @Config(sdk = [35])
    fun assistantsAreNotMentionedBeforeAndroid16() {
        assertEquals(Res.string.automation_intro, automationIntro())
        assertEquals(Res.string.automation_setup_tasker_title, automationSetupTitle())
    }

    @Test
    @Config(sdk = [37])
    fun assistantsAreMentionedFromAndroid16() {
        assertEquals(Res.string.automation_intro_assistants, automationIntro())
    }

    @Test
    @Config(sdk = [35])
    fun pageTurnsEachAccessOnSeparatelyAndPointsToTasker() {
        val state = AppState()
        show(state)

        composeTestRule.onNodeWithText("Let apps like Tasker add transactions or read your budget.", substring = true).assertExists()
        composeTestRule.onNodeWithText("any automation app on this device can use it", substring = true).assertExists()
        composeTestRule.onNodeWithText("assistants", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Encrypted budget", substring = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Add transactions").assertIsOff().performClick()
        assertTrue(state.automationWritesEnabled)
        assertFalse(state.automationReadsEnabled)
        composeTestRule.onNodeWithText("Read balances").assertIsOff()
        composeTestRule.onNodeWithText("Add transactions").assertIsOn()
        composeTestRule.onNodeWithText("Shortcuts", substring = true).assertDoesNotExist()

        composeTestRule.onNodeWithText("Set up in Tasker").performScrollTo().performClick()
        composeTestRule.onNodeWithText("In Tasker, add a Plugin action, event or state").assertExists()
    }

    @Test
    @Config(sdk = [35])
    fun exposureOpensAsAShortList() {
        show(AppState())

        composeTestRule.onNodeWithText("Nothing can be changed or deleted").assertDoesNotExist()
        composeTestRule.onNodeWithText("What apps can add and see").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Nothing can be changed or deleted").assertExists()
        composeTestRule.onNodeWithText("No transactions, payees or notes").assertExists()
        composeTestRule
            .onNodeWithText("Reads work only while Schedule background sync keeps the password on this device", substring = true)
            .assertExists()
    }

    @Test
    @Config(sdk = [35])
    fun encryptedBudgetWithoutAKeptPasswordSaysWhyUnderEachSwitch() {
        show(
            AppState().apply {
                selectedBudgetId = "budget-1"
                selectedBudgetEncrypted = true
            },
        )

        composeTestRule.onAllNodesWithText("Encrypted budget: reads need Schedule background sync").assertCountEquals(2)
        composeTestRule.onNodeWithText("Log new transactions from other apps").assertDoesNotExist()
    }

    @Test
    @Config(sdk = [35])
    fun sampleBudgetKeepsBothSwitchesOffAndSaysWhy() {
        val state =
            AppState().apply {
                selectedBudgetId = "demo-envelope"
                automationWritesEnabled = true
            }
        show(state)

        composeTestRule.onAllNodesWithText("Not available with sample data").assertCountEquals(2)
        composeTestRule
            .onNodeWithText("Add transactions")
            .assertIsOff()
            .assertIsNotEnabled()
            .performClick()
        composeTestRule.onNodeWithText("Read balances").assertIsOff().assertIsNotEnabled()
        assertFalse(state.automationReadsEnabled)
    }
}
