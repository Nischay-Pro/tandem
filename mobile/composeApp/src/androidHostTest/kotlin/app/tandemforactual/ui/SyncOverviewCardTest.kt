package app.tandemforactual.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.ui.core.session.SyncRecovery
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.sync.SyncConnection
import app.tandemforactual.ui.feature.sync.SyncOverviewCard
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SyncOverviewCardTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun sampleBudgetSaysItStaysOnTheDeviceInsteadOfOffline() {
        show(sample = true)
        composeTestRule.onNodeWithText("Saved on this device.").assertExists()
        composeTestRule.onNodeWithText("You’re offline.").assertDoesNotExist()
        composeTestRule.onNodeWithText("Try connecting again").assertDoesNotExist()
    }

    @Test
    fun deviceWithoutANetworkIsToldItIsOffline() {
        show(sample = false, SyncConnection(serverReachable = false, deviceOnline = false, serverHost = "budget.example.com"))
        composeTestRule.onNodeWithText("You’re offline.").assertExists()
        composeTestRule.onNodeWithText("Showing the budget saved on this device", substring = true).assertExists()
        composeTestRule.onNodeWithText("Try connecting again").assertExists()
    }

    @Test
    fun deviceOnlineButServerSilentNamesTheServer() {
        show(sample = false, SyncConnection(serverReachable = false, deviceOnline = true, serverHost = "budget.example.com"))
        composeTestRule.onNodeWithText("Can’t reach budget.example.com.").assertExists()
        composeTestRule.onNodeWithText("You’re offline.").assertDoesNotExist()
        composeTestRule.onNodeWithText("Showing the budget saved on this device", substring = true).assertExists()
    }

    @Test
    fun unknownServerAddressFallsBackToActual() {
        show(sample = false, SyncConnection(serverReachable = false))
        composeTestRule.onNodeWithText("Can’t reach Actual.").assertExists()
    }

    private fun show(
        sample: Boolean,
        connection: SyncConnection = SyncConnection(serverReachable = false),
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SyncOverviewCard(
                    budgetName = "Budget",
                    sample = sample,
                    attentionCount = 0,
                    waitingCount = 0,
                    isSyncing = false,
                    connection = connection,
                    syncError = null,
                    syncRecovery = SyncRecovery.RETRY,
                    onRecover = {},
                    lastSyncedAtEpochMs = null,
                    nowEpochMilliseconds = 0L,
                    onSyncNow = {},
                    onPendingClick = {},
                    onReviewClick = {},
                )
            }
        }
    }
}
