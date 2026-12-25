package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.layout.Column
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.CHANGED_ON_ANOTHER_DEVICE
import app.tandemforactual.data.actual.MOVE_SOURCE_SHORT
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.BUDGET_MUTATION_RECORD
import app.tandemforactual.ui.core.INVALID_REQUEST_ERROR_CODE
import app.tandemforactual.ui.core.OPERATION_REJECTED_ERROR_CODE
import app.tandemforactual.ui.core.QUEUED_STATUS
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.activityTransaction
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BudgetMutationRejectionWordingTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val noSession = TandemMobileSession(TandemApiClient(), null, { 0L })

    private val move =
        QueuedBudgetReorder("budget-1", "budget-2026-11", BudgetReorderKind.MOVE_BUDGET_MONEY, "a:b", null, emptyList(), null)

    private fun rejected(errorCode: String) =
        OutboxOperationEntity(
            operationId = errorCode,
            idempotencyKey = errorCode,
            budgetId = "budget-1",
            recordType = BUDGET_MUTATION_RECORD,
            recordId = "a:b",
            action = BudgetReorderKind.MOVE_BUDGET_MONEY.name,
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
            status = REJECTED_STATUS,
            attemptCount = 1,
            serverOperationId = null,
            lastErrorCode = errorCode,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
        )

    @Composable
    private fun budgetMutationWording(
        operation: OutboxOperationEntity,
        budgetReplaced: Boolean,
    ): Pair<String, String> =
        budgetMutationOutcomeExplanation(operation, move, budgetReplaced) to
            budgetMutationReason(operation, move, "Car maintenance", budgetReplaced, noSession)

    private fun wording(errorCode: String): Pair<String, String> {
        var wording = "" to ""
        composeTestRule.setContent {
            val operation = rejected(errorCode)
            wording = budgetMutationWording(operation, budgetReplaced = false)
        }
        composeTestRule.waitForIdle()
        return wording
    }

    @Test
    fun aMoveStoppedOnThisDeviceNamesTheRuleItFailedAndNotActual() {
        assertEquals(
            "Stopped here before reaching Actual. Your budget is unchanged." to
                "The source category doesn’t have that much. Nothing moved.",
            wording(MOVE_SOURCE_SHORT),
        )
    }

    @Test
    fun aNewerChangeOnAnotherDeviceOffersBothVersionsInsteadOfARejection() {
        val chosen = mutableListOf<String>()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    NewerChangeChoice(true, true, false, { chosen += "mine" }, { chosen += "actual" })
                    Text(budgetMutationReason(rejected(CHANGED_ON_ANOTHER_DEVICE), move, "Food", false, noSession))
                }
            }
        }
        composeTestRule.onNodeWithText("Another device changed this after you", substring = true).assertExists()
        composeTestRule.onNodeWithText("Use my change").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("Keep Actual’s version").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()
        assertEquals(listOf("mine", "actual"), chosen)
    }

    @Test
    fun anUnnamedLocalCheckSaysItNeverReachedActual() {
        assertEquals(
            "Stopped here before reaching Actual. Your budget is unchanged." to
                "This change failed Tandem’s checks and wasn’t sent.",
            wording(INVALID_REQUEST_ERROR_CODE),
        )
    }

    @Test
    fun aMoveActualMayAlreadyHaveNeverPreviewsAnotherOne() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        session.selectedBudgetMonthRecord =
            activityTransaction("2026-11", "2026-11-01", 0).copy(
                remoteJson = """{"categoryGroups":[{"categories":[{"id":"a","budgeted":43500},{"id":"b","budgeted":9500}]}]}""",
            )
        val sent = move.copy(payloadJson = """{"month":"2026-11","fromCategoryId":"a","toCategoryId":"b","amountMinor":500}""")
        val waiting = rejected("retry-later").copy(status = QUEUED_STATUS)
        var queued = 0
        var unknown = 0
        composeTestRule.setContent {
            queued = reviewedAmountChanges(waiting, sent, AppState(), session).size
            unknown = reviewedAmountChanges(waiting.copy(status = UNCERTAIN_STATUS), sent, AppState(), session).size
        }
        composeTestRule.waitForIdle()

        assertEquals(2 to 0, queued to unknown)
    }

    @Test
    fun aWaitingChangeInAReplacedBudgetNeverSaysItWillBeSent() {
        val waiting = rejected("retry-later").copy(status = QUEUED_STATUS)
        var kept = "" to ""
        var stranded = "" to ""
        composeTestRule.setContent {
            kept = budgetMutationWording(waiting, budgetReplaced = false)
            stranded = budgetMutationWording(waiting, budgetReplaced = true)
        }
        composeTestRule.waitForIdle()

        assertEquals(
            "Saved on this device. Waiting to sync." to "Saved here and waiting to be sent.",
            kept,
        )
        assertEquals("Saved on this device", stranded.first)
        assertTrue(stranded.second.startsWith("This change’s budget is gone from this server"), stranded.second)
    }

    @Test
    fun onlyAChangeActualRefusedSaysActualRejectedIt() {
        assertEquals("Actual rejected this. The previous value is unchanged.", wording(OPERATION_REJECTED_ERROR_CODE).first)
    }

    @Test
    fun onlyAMoveOutOfToBudgetSaysActualMayMoveLess() {
        fun move(payload: String) =
            QueuedBudgetReorder(
                "budget-1",
                "budget-2026-11",
                BudgetReorderKind.MOVE_BUDGET_MONEY,
                "a:b",
                null,
                emptyList(),
                null,
                payloadJson = payload,
            )
        var notes = emptyList<String?>()
        composeTestRule.setContent {
            notes =
                listOf(
                    toBudgetCapNote(move("""{"month":"2026-11","fromCategoryId":"to-budget","toCategoryId":"b","amountMinor":5}""")),
                    toBudgetCapNote(move("""{"month":"2026-11","fromCategoryId":"a","toCategoryId":"to-budget","amountMinor":5}""")),
                    toBudgetCapNote(null),
                )
        }
        composeTestRule.waitForIdle()

        assertEquals(
            listOf("If To budget has less than this on arrival, only that moves.", null, null),
            notes,
        )
    }

    private fun reason(
        recordType: String,
        mutation: QueuedBudgetReorder?,
        session: TandemMobileSession,
        status: String = REJECTED_STATUS,
    ): String {
        val operation =
            rejected(INVALID_REQUEST_ERROR_CODE).copy(
                recordType = recordType,
                recordId = "gone",
                action = mutation?.kind?.name ?: "EDIT",
                status = status,
            )
        var text = ""
        composeTestRule.setContent { text = budgetMutationReason(operation, mutation, "Library card", false, session) }
        composeTestRule.waitForIdle()
        return text
    }

    private fun change(kind: BudgetReorderKind) = QueuedBudgetReorder("budget-1", "scope", kind, "gone", null, emptyList(), null)

    private fun other(type: String) = activityTransaction("other", "2026-11-01", 0).copy(recordType = type)

    @Test
    fun aRenameOfAPayeeMergedAwayInActualSaysSo() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        session.payeeRecords = listOf(other("payee"))

        assertEquals(
            "This payee was merged or deleted in Actual.",
            reason(BUDGET_MUTATION_RECORD, change(BudgetReorderKind.RENAME_PAYEE), session),
        )
    }

    @Test
    fun aRenameOfADeletedAccountSaysSo() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        session.accountRecords = listOf(other("account"))

        assertEquals(
            "This account was deleted in Actual.",
            reason(BUDGET_MUTATION_RECORD, change(BudgetReorderKind.RENAME_ACCOUNT), session),
        )
    }

    @Test
    fun aRenameOfADeletedCategorySaysSo() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        session.categoryRecords = listOf(other("category"))

        assertEquals(
            "This category was deleted in Actual.",
            reason(BUDGET_MUTATION_RECORD, change(BudgetReorderKind.RENAME_CATEGORY), session),
        )
    }

    @Test
    fun aScheduleEditOfADeletedScheduleSaysSo() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        session.scheduleRecords = listOf(other("schedule"))

        assertEquals("This schedule was deleted in Actual.", reason(SCHEDULE_ACTION_RECORD, null, session))
    }

    @Test
    fun aPayeeThatStillExistsKeepsTheGenericCheckMessage() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        session.payeeRecords = listOf(other("payee"), other("payee").copy(recordId = "gone"))

        assertEquals(
            "This change failed Tandem’s checks and wasn’t sent.",
            reason(BUDGET_MUTATION_RECORD, change(BudgetReorderKind.RENAME_PAYEE), session),
        )
    }

    @Test
    fun anImportWithAnUnknownStatusSaysWhereToLook() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        session.accountRecords = listOf(other("account").copy(recordId = "account-1", displayName = "Everyday Checking"))
        val import =
            change(BudgetReorderKind.IMPORT_STATEMENT).copy(
                payloadJson =
                    """{"accountId":"account-1","transactions":[{"date":"2026-12-03","payeeName":"Corner Bakery"},{"date":"2026-12-18"}]}""",
            )

        val text = reason(BUDGET_MUTATION_RECORD, import, session, UNCERTAIN_STATUS)

        assertTrue(text.startsWith("Look in Everyday Checking from "), text)
        assertTrue(text.endsWith("."), text)
    }

    @Test
    fun aBudgetAmountReviewShowsItsMonth() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                BudgetMutationChangeDetails(
                    "Assign money",
                    null,
                    listOf(BudgetAmountChange("Groceries", "120.00", "150.00")),
                    month = "December 2026",
                )
            }
        }

        composeTestRule.onNodeWithText("December 2026").assertExists()
    }
}
