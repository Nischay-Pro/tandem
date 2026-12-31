package app.tandemforactual.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.BudgetSyncOverview
import app.tandemforactual.ui.core.session.SyncRecovery
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.UnsentRead
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.sync.SyncCenterBudgets
import app.tandemforactual.ui.feature.sync.SyncConnection
import app.tandemforactual.ui.feature.sync.SyncOverviewCard
import kotlin.test.assertEquals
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

    @Test
    fun aReplacedBudgetNeverOffersToSyncItsChanges() {
        var chosen = 0
        show(
            sample = false,
            SyncConnection(serverReachable = true, budgetReplaced = true),
            waitingCount = 2,
            recovery = SyncRecovery.CHOOSE_BUDGET,
            onRecover = { chosen++ },
        )

        composeTestRule.onNodeWithText("Saved on this device.").assertExists()
        composeTestRule.onNodeWithText("2 changes are saved on this device. They can’t sync", substring = true).assertExists()
        composeTestRule.onNodeWithText("Ready to sync.").assertDoesNotExist()
        composeTestRule.onNodeWithText("Sync 2 changes").assertDoesNotExist()
        composeTestRule.onNodeWithText("Choose another budget").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.runOnIdle { assertEquals(1, chosen) }
    }

    @Test
    fun plansWaitingAfterAFailedSyncAreNamedAsPlans() {
        show(sample = false, SyncConnection(serverReachable = true, onlyPlansWaiting = true), waitingCount = 7, syncError = "Sync failed")

        composeTestRule.onNodeWithText("Your 7 plan changes are saved on this device.", substring = true).assertExists()
    }

    @Test
    fun aBudgetOnTheServerStillOffersToSyncItsChanges() {
        show(sample = false, SyncConnection(serverReachable = true), waitingCount = 2)

        composeTestRule.onNodeWithText("Ready to sync.").assertExists()
        composeTestRule.onNodeWithText("Sync 2 changes").assertExists()
    }

    @Test
    fun noRowSaysNothingWaitsBeforeThatIsKnown() {
        show(sample = false, SyncConnection(serverReachable = false, deviceOnline = false), unsentRead = UnsentRead.UNDER_WAY)

        composeTestRule.onNodeWithText("Checking…").assertExists()
        composeTestRule.onNodeWithText("No changes waiting to upload").assertDoesNotExist()
    }

    @Test
    fun aCopyThatCannotBeReadHasNoCountInTheSummary() {
        show(sample = false, SyncConnection(serverReachable = true), lastSyncedAtEpochMs = 0L, unsentRead = UnsentRead.FAILED)

        composeTestRule.onNodeWithText("Couldn’t read the changes on this device.").assertExists()
        composeTestRule.onNodeWithText("No changes waiting to upload").assertDoesNotExist()
        composeTestRule.onNodeWithText("Checking…").assertDoesNotExist()
        composeTestRule.onNodeWithText("Up to date.").assertDoesNotExist()
    }

    @Test
    fun theOpenBudgetsRowSaysCheckingBeforeItsCountIsKnown() {
        val row =
            BudgetSyncOverview(
                budgetId = "budget-1",
                name = "Household",
                open = true,
                locked = false,
                lastSyncedAtEpochMs = 0L,
                failed = false,
                waiting = 0,
                needsReview = 0,
                counted = false,
            )

        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.entries.first()) {
                SyncCenterBudgets(listOf(row), TandemMobileSession(TandemApiClient(), null, { 0L })) {}
            }
        }

        composeTestRule.onNodeWithText("Checking…", substring = true).assertExists()
    }

    @Test
    fun nothingSaysUpToDateBeforeTheCopyIsRead() {
        show(sample = false, SyncConnection(serverReachable = true), lastSyncedAtEpochMs = 0L, unsentRead = UnsentRead.UNDER_WAY)

        composeTestRule.onNodeWithText("Up to date.").assertDoesNotExist()
        composeTestRule.onNodeWithText("Ready to sync.").assertExists()
    }

    private fun show(
        sample: Boolean,
        connection: SyncConnection = SyncConnection(serverReachable = false),
        waitingCount: Int = 0,
        recovery: SyncRecovery = SyncRecovery.RETRY,
        onRecover: () -> Unit = {},
        lastSyncedAtEpochMs: Long? = null,
        unsentRead: UnsentRead = UnsentRead.DONE,
        syncError: String? = null,
    ) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SyncOverviewCard(
                    budgetName = "Budget",
                    sample = sample,
                    attentionCount = 0,
                    waitingCount = waitingCount,
                    isSyncing = false,
                    connection = connection,
                    syncError = syncError,
                    syncRecovery = recovery,
                    onRecover = onRecover,
                    lastSyncedAtEpochMs = lastSyncedAtEpochMs,
                    unsentRead = unsentRead,
                    nowEpochMilliseconds = 0L,
                    onSyncNow = {},
                    onPendingClick = {},
                    onReviewClick = {},
                )
            }
        }
    }
}
