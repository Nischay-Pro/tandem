package app.tandemforactual.ui.app

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class PlanningRecoveryKeyPageTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val opened = mutableListOf<AppRoute>()
    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private val session = TandemMobileSession(TandemApiClient(), null, { 0L })

    private fun show(
        route: AppRoute,
        status: PlanningSyncStatus = PlanningSyncStatus.SYNCED,
    ) {
        session.planning.syncStatus = status
        val navigation =
            AppNavigation(
                open = { opened += it },
                reset = {},
                replaceTop = {},
                newTransaction = {},
                selectTab = {},
                back = {},
                backToList = {},
            )
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                screenRegistry.getValue(route)(sampleScreenContext(route, state, session, navigation))
            }
        }
    }

    private fun keyRow() = composeTestRule.onNode(hasText("Planning recovery key") and hasClickAction())

    private fun attentionBadges() = composeTestRule.onAllNodesWithContentDescription("Needs attention", useUnmergedTree = true)

    @Test
    @Config(qualifiers = WindowPresets.PHONE)
    fun settingsFlagsAnUnsavedKeyAndOpensItsPage() {
        show(AppRoute.SETTINGS)

        keyRow().performScrollTo()
        composeTestRule.onNodeWithText(NOT_SAVED).assertExists()
        attentionBadges().assertCountEquals(1)
        composeTestRule.onAllNodesWithText("Save your recovery key").assertCountEquals(0)

        keyRow().performClick()
        assertEquals(listOf(AppRoute.PLANNING_RECOVERY_KEY), opened)

        composeTestRule.runOnIdle { session.planning.keyring.markRecoveryKeySaved(BUDGET) }
        composeTestRule.onNodeWithText("Add another device to your synced planning").assertExists()
        attentionBadges().assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = WindowPresets.PHONE)
    fun settingsSaysWhenThisDeviceNeedsAnotherDevicesKey() {
        show(AppRoute.SETTINGS, PlanningSyncStatus.NEEDS_RECOVERY_KEY)

        keyRow().performScrollTo()
        composeTestRule.onNodeWithText("Needs your recovery key").assertExists()
        attentionBadges().assertCountEquals(1)
    }

    @Test
    @Config(qualifiers = WindowPresets.PHONE)
    fun settingsHidesTheRowWhenPlanningSyncIsOffOrTheBudgetIsEncrypted() {
        state.selectedBudgetEncrypted = true
        show(AppRoute.SETTINGS)

        composeTestRule.onAllNodesWithText("Privacy and security").onFirst().performScrollTo()
        composeTestRule.onAllNodesWithText("Planning recovery key").assertCountEquals(0)
        composeTestRule.runOnIdle {
            state.selectedBudgetEncrypted = false
            session.planning.syncStatus = PlanningSyncStatus.OFF
        }
        composeTestRule.onAllNodesWithText("Planning recovery key").assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = WindowPresets.PHONE)
    fun thePageShowsTheKeyRowsUnderAnIntro() {
        show(AppRoute.PLANNING_RECOVERY_KEY)

        composeTestRule.onNodeWithText("Your recovery key").assertExists()
        composeTestRule
            .onNodeWithText(
                "Planning details like savings goals are encrypted before they sync. To add a device, enter this key there. " +
                    "Keep it somewhere safe.",
            ).assertExists()
        keyRow().assertExists()
        composeTestRule.onNodeWithText("Save your recovery key").assertExists()

        composeTestRule.runOnIdle { session.planning.keyring.markRecoveryKeySaved(BUDGET) }
        composeTestRule.onAllNodesWithText("Save your recovery key").assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = WindowPresets.PHONE)
    fun thePageExplainsWhenTheBudgetNeedsNoKey() {
        show(AppRoute.PLANNING_RECOVERY_KEY, PlanningSyncStatus.OFF)

        composeTestRule.onNodeWithText("Your recovery key").assertExists()
        composeTestRule.onNodeWithText("This budget doesn’t use a planning recovery key.", substring = true).assertExists()
        composeTestRule.onAllNodesWithText("Save your recovery key").assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = WindowPresets.LARGE)
    fun wideSettingsOpenThePageBesideTheListAndBothFollowTheSave() {
        show(AppRoute.SETTINGS)

        keyRow().performScrollTo().performClick()
        composeTestRule.onNodeWithText("Your recovery key").assertExists()
        composeTestRule.onNode(hasText(NOT_SAVED) and hasClickAction()).assertIsSelected()
        assertEquals(emptyList(), opened)

        composeTestRule.runOnIdle { session.planning.keyring.markRecoveryKeySaved(BUDGET) }
        composeTestRule.onAllNodesWithText("Save your recovery key").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Add another device to your synced planning").assertCountEquals(2)
    }

    private companion object {
        const val BUDGET = "budget-1"
        const val NOT_SAVED = "Not saved yet. Keep it somewhere safe in case you lose this device"
    }
}
