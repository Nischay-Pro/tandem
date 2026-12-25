package app.tandemforactual.ui.feature.transactions

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.data.store.readPendingWrites
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class SplitEditWaitingDetailTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val database: TandemDatabase = newDatabase()
    private val repository = LocalBudgetRepository(database) { 1_000L }

    @After
    fun closeDatabase() = database.close()

    private val original =
        """{"id":"edeka","amount":-8500,"account":"checking","isParent":true,"subtransactions":[""" +
            """{"id":"c1","amount":-6000,"category":"food"},{"id":"c2","amount":-2500,"category":"home"}]}"""
    private val edited =
        """{"id":"edeka","amount":-8500,"account":"checking","isParent":true,"subtransactions":[""" +
            """{"id":"c1","amount":-5500,"category":"food"},{"id":"c2","amount":-3000,"category":"home"}]}"""

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun linesEditedOfflineShowAtOnceEvenWhenTheRecentListDoesNotHoldTheSplit() {
        runBlocking {
            repository.applyFullSnapshot(
                budgetId = "budget-1",
                generation = "generation-1",
                cursor = "cursor-1",
                expectedCheckpoint = null,
                records = listOf(RemoteBudgetRecord("budget-1", "transaction", "edeka", "revision-1", original, "generation-1")),
            )
        }
        val state =
            AppState().apply {
                selectedBudgetId = "budget-1"
                selectedTransactionRecordId = "edeka"
                selectedTransactionIsLive = true
                selectedTransactionAmountMinor = -8_500L
            }
        val session = TandemMobileSession(TandemApiClient(), database, { 1_000L })
        val navigation =
            AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionDetailScreen(state, session, navigation, merchantIconMatcher = null)
            }
        }
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithTextCount(state.formatCurrency(-6_000)) > 0
        }

        runBlocking {
            repository.enqueueWrite(
                LocalWriteRequest(
                    operationId = "edit-lines",
                    idempotencyKey = "edit-lines",
                    budgetId = "budget-1",
                    recordType = "transaction",
                    recordId = "edeka",
                    action = LocalWriteAction.UPDATE,
                    baseRevision = "revision-1",
                    baseSnapshotJson = original,
                    patchJson = edited.substringAfter("\"isParent\":true,").let { "{$it" },
                    optimisticJson = edited,
                    createdAtEpochMs = 1_000L,
                    optimisticProjection = LocalRecordProjection(null, "checking", null, null, -8_500L, null),
                ),
            )
            session.pendingWrites = repository.readPendingWrites("budget-1")
        }

        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithTextCount(state.formatCurrency(-5_500)) > 0
        }
        composeTestRule.onNodeWithText(state.formatCurrency(-3_000), useUnmergedTree = true).assertExists()
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(text: String): Int =
        onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().size
}
