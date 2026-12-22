package app.tandemforactual.ui.feature.settings

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.ActualBudgetFiles
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.PRIVATE
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.UnsyncedPlanningRecord
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.claimBudgets
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.ChangedCopy
import app.tandemforactual.ui.core.session.EncryptedBudgetVault
import app.tandemforactual.ui.core.session.LockedVault
import app.tandemforactual.ui.core.session.SetAsideVault
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.eraseLossSummary
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_erase_loss_other
import app.tandemforactual.ui.generated.resources.session_erase_loss_other_budgets
import app.tandemforactual.ui.generated.resources.session_erase_loss_saved_reports
import app.tandemforactual.ui.generated.resources.session_list_and
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EraseDataConfirmationTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    private val database: TandemDatabase = databases.open()

    private var opened: AppRoute? = null
    private val navigation =
        AppNavigation(open = { opened = it }, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private fun show(
        state: AppState = AppState().apply { selectedBudgetId = "budget-1" },
        vault: EncryptedBudgetVault? = null,
        copy: ActualBudgetFiles? = null,
    ) {
        val session = TandemMobileSession(TandemApiClient(budgetFiles = copy), database, { 1_000L }, budgetVault = vault)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ServerDeviceScreen(state, "Pixel", session, navigation, onForgetDevice = {}, onForgetDeviceLocally = {})
            }
        }
        composeTestRule.onNodeWithText("Sign out and erase data").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodesWithText("Erase").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun awaitText(text: String) {
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun erasingSaysWhichPlanningRecordsExistOnlyHereAndOffersABackup() {
        runBlocking {
            val store = PlanningStore(database.planningRecordDao(), "budget-1", PlanningCipher(PlanningCipher.newKey())) { 1L }
            store.put("goal-1", SavingsGoal.TYPE, JsonObject(emptyMap()))
            store.put("goal-2", SavingsGoal.TYPE, JsonObject(emptyMap()))
            store.put("bill-1", SharedBill.TYPE, JsonObject(emptyMap()))
        }
        show()

        awaitText("2 goals and 1 shared bill haven’t synced anywhere else. Erasing deletes them for good.")
        composeTestRule.onNodeWithText("Erase").assertIsEnabled()
        composeTestRule.onNodeWithText("Back up first").performClick()
        composeTestRule.runOnIdle { assertEquals(AppRoute.EXPORT, opened) }
    }

    @Test
    fun erasingNamesPrivatePlansToo() {
        runBlocking {
            PlanningStore(database.planningRecordDao(), "budget-1", PlanningCipher(PlanningCipher.newKey())) { 1L }
                .put("goal-1", SavingsGoal.TYPE, JsonObject(mapOf(PRIVATE to JsonPrimitive(true))))
        }
        show()

        awaitText("1 goal haven’t synced anywhere else. Erasing deletes them for good.")
    }

    @Test
    fun erasingSaysALockedEncryptedBudgetCantBeChecked() {
        show(vault = LockedVault)

        awaitText("An encrypted budget is locked, so Tandem can’t tell whether it has plans or unsent changes.")
    }

    @Test
    fun erasingSaysAnOldCopyGoesToo() {
        show(vault = SetAsideVault)

        awaitText("An encrypted budget has an old copy on this device that Tandem can’t open.")
        composeTestRule.onAllNodesWithText("is locked", substring = true).assertCountEquals(0)
    }

    @Test
    fun unsentEditsBlockErasingBeforeConfirming() {
        runBlocking { database.outboxDao().put(queuedWrite()) }
        show()

        awaitText(BLOCKED)
        composeTestRule.onNodeWithText("Erase").assertIsNotEnabled()
    }

    @Test
    fun changesOnlyTheCopyHoldsBlockErasingWithTheSameMessage() {
        claimBudget()
        show(copy = ChangedCopy())

        awaitText(BLOCKED)
        composeTestRule.onNodeWithText("Erase").assertIsNotEnabled()
        composeTestRule.onNodeWithText(MAYBE_UNSENT, substring = true).assertDoesNotExist()
    }

    @Test
    fun aCopyThatCantTellIsMentionedBeforeErasing() {
        show(copy = ChangedCopy(exact = false))

        awaitText(MAYBE_UNSENT)
        composeTestRule.onNodeWithText("Erase").assertIsEnabled()
    }

    @Test
    fun aCopyActualHasAllOfAddsNoWarning() {
        claimBudget()
        show(copy = ChangedCopy(changes = 0))

        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasText("Erase") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText(MAYBE_UNSENT, substring = true).assertDoesNotExist()
    }

    private fun claimBudget() = runBlocking { AppPreferencesStore(database).claimBudgets("owner", listOf("budget-1")) }

    @Test
    fun summaryNamesKindsAndPointsAtOtherBudgets() {
        assertNull(eraseLossSummary(emptyList(), "budget-1"))
        assertEquals(
            uiText(
                Res.string.session_erase_loss_other_budgets,
                uiText(
                    Res.string.session_list_and,
                    pluralUiText(Res.plurals.session_erase_loss_saved_reports, 1, "1"),
                    pluralUiText(Res.plurals.session_erase_loss_other, 2, "2"),
                ),
            ),
            eraseLossSummary(
                listOf(
                    UnsyncedPlanningRecord("budget-1", "planning.custom_report"),
                    UnsyncedPlanningRecord("budget-1", "planning.settings"),
                    UnsyncedPlanningRecord("budget-2", "profile.jurisdiction_period"),
                ),
                "budget-1",
            ),
        )
    }

    private fun queuedWrite() =
        OutboxOperationEntity(
            operationId = "edit-1",
            idempotencyKey = "edit-1-key",
            budgetId = "budget-1",
            recordType = "transaction",
            recordId = "txn-1",
            action = "UPDATE",
            baseRevision = null,
            baseSnapshotJson = null,
            patchJson = "{}",
            optimisticJson = null,
            optimisticRecordDate = null,
            optimisticAccountId = null,
            optimisticCategoryId = null,
            optimisticPayeeId = null,
            optimisticAmountMinor = null,
            optimisticBudgetMonth = null,
            status = "queued",
            attemptCount = 0,
            serverOperationId = null,
            lastErrorCode = null,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
        )

    private companion object {
        const val BLOCKED =
            "Some changes haven’t reached Actual yet: Saved budget. Open that budget, then sync or resolve its changes before signing out."
        const val MAYBE_UNSENT = "Some changes may be saved only on this device and would be deleted for good."
    }
}
