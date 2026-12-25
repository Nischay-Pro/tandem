package app.tandemforactual.ui.feature.sync

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.SCHEDULE_ACTION_RECORD
import app.tandemforactual.ui.core.SKIP_ACTION
import app.tandemforactual.ui.core.UNCERTAIN_STATUS
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.pendingTransactionWrite
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.record
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Texts built from queued changes name a category, payee or schedule only while names are shown. */
@RunWith(RobolectricTestRunner::class)
class HideNamesQueuedChangesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val session =
        TandemMobileSession(TandemApiClient(), null, { 0L }).apply {
            categoryRecords = listOf(record("category", "c1", "Groceries"), record("category", "c2", "Dining Out"))
        }
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private fun move(
        kind: BudgetReorderKind,
        itemId: String = "c1",
        targetId: String? = null,
        name: String? = null,
        payload: String? = null,
    ) = QueuedBudgetReorder("budget-1", "budget", kind, itemId, targetId, emptyList(), null, name = name, payloadJson = payload)

    private fun texts(
        maskNames: Boolean,
        build: @androidx.compose.runtime.Composable () -> List<String>,
    ): List<String> {
        var shown = emptyList<String>()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalMaskNames provides maskNames) { shown = build() }
            }
        }
        composeTestRule.waitForIdle()
        return shown
    }

    private fun assertNone(
        names: List<String>,
        shown: List<String>,
    ) = assertTrue(shown.none { text -> names.any { it in text } }, "names shown: $shown")

    private fun assertAll(
        names: List<String>,
        shown: List<String>,
    ) = assertTrue(names.all { name -> shown.any { name in it } }, "names missing: $shown")

    private fun assertNames(
        maskNames: Boolean,
        names: List<String>,
        shown: List<String>,
    ) = if (maskNames) assertNone(names, shown) else assertAll(names, shown)

    private fun screenText(): List<String> =
        composeTestRule
            .onAllNodes(SemanticsMatcher("any") { true })
            .fetchSemanticsNodes()
            .flatMap { node ->
                node.config
                    .getOrNull(SemanticsProperties.Text)
                    .orEmpty()
                    .map { it.text } +
                    node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            }

    private val moveMoney =
        move(BudgetReorderKind.MOVE_BUDGET_MONEY, payload = """{"amountMinor":5000,"fromCategoryId":"c1","toCategoryId":"c2"}""")

    private fun checkMoveMoney(maskNames: Boolean) {
        val shown =
            texts(maskNames) {
                listOf(
                    budgetMutationPendingSummary(moveMoney, AppState(), session),
                    budgetMutationChangeTitle(moveMoney, "", AppState(), session),
                )
            }
        assertNames(maskNames, listOf("Groceries", "Dining Out"), shown)
    }

    @Test
    fun aQueuedMoveOfMoneyHidesBothCategories() = checkMoveMoney(true)

    @Test
    fun aQueuedMoveOfMoneyNamesBothCategoriesWhileNamesAreShown() = checkMoveMoney(false)

    private fun checkRename(maskNames: Boolean) {
        val rename = move(BudgetReorderKind.RENAME_CATEGORY, name = "Weekend Cafes")
        val shown = texts(maskNames) { listOf(budgetMutationPendingSummary(rename, AppState(), session)) }
        assertNames(maskNames, listOf("Weekend Cafes"), shown)
    }

    @Test
    fun aQueuedRenameHidesTheNewName() = checkRename(true)

    @Test
    fun aQueuedRenameNamesTheNewNameWhileNamesAreShown() = checkRename(false)

    private fun checkDelete(maskNames: Boolean) {
        val delete = move(BudgetReorderKind.DELETE_CATEGORY, targetId = "c2")
        val shown =
            texts(maskNames) {
                listOf(
                    budgetMutationPendingSummary(delete, AppState(), session),
                    budgetMutationChangeTitle(delete, "", AppState(), session),
                )
            }
        assertNames(maskNames, listOf("Dining Out"), shown)
    }

    @Test
    fun aQueuedDeleteHidesTheCategoryItMovesTo() = checkDelete(true)

    @Test
    fun aQueuedDeleteNamesTheCategoryItMovesToWhileNamesAreShown() = checkDelete(false)

    private fun checkUncertain(maskNames: Boolean) {
        val operation = pendingTransactionWrite(status = UNCERTAIN_STATUS)
        val transaction = TransactionItem("Costco Gas", "Fuel", "Today", -4_000L, "", recordId = "transaction-1")
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalMaskNames provides maskNames) {
                    UncertainWriteDetailsScreen(
                        state = AppState(),
                        operation = operation,
                        transaction = transaction,
                        isChecked = true,
                        isNotFound = false,
                        checkError = null,
                        isSyncing = false,
                        onCheckStatus = {},
                        onRetry = {},
                        onDiscard = {},
                        onReviewConflict = {},
                        onReviewRejected = {},
                        onDone = {},
                    )
                }
            }
        }
        composeTestRule.onNodeWithText("Remove edit").performClick()
        composeTestRule.waitForIdle()
        assertNames(maskNames, listOf("Costco Gas"), screenText())
    }

    @Test
    fun anUncertainWriteHidesThePayeeInItsCardAndRemovalWarning() = checkUncertain(true)

    @Test
    fun anUncertainWriteNamesThePayeeWhileNamesAreShown() = checkUncertain(false)

    private fun checkStranded(
        maskNames: Boolean,
        operation: OutboxOperationEntity,
        name: String,
    ) {
        val schedule =
            LiveScheduleSummary(
                "schedule-1",
                "Netflix Family Plan",
                "2026-12-01",
                "\"2026-12-01\"",
                null,
                null,
                null,
                -1_599L,
                null,
                "is",
                true,
            )
        val transaction = TransactionItem("Costco Gas", "Fuel", "Today", -4_000L, "", recordId = "transaction-1")
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalMaskNames provides maskNames) {
                    ReplacedBudgetWriteScreen(operation, AppState(), session, navigation, listOf(transaction), listOf(schedule)) {}
                }
            }
        }
        composeTestRule.waitForIdle()
        assertNames(maskNames, listOf(name), screenText())
    }

    private val scheduleWrite: OutboxOperationEntity
        get() = pendingTransactionWrite().copy(recordType = SCHEDULE_ACTION_RECORD, recordId = "schedule-1", action = SKIP_ACTION)

    @Test
    fun aStrandedScheduleChangeHidesTheScheduleName() = checkStranded(true, scheduleWrite, "Netflix Family Plan")

    @Test
    fun aStrandedScheduleChangeNamesTheScheduleWhileNamesAreShown() = checkStranded(false, scheduleWrite, "Netflix Family Plan")

    @Test
    fun aStrandedTransactionHidesItsPayee() = checkStranded(true, pendingTransactionWrite(), "Costco Gas")

    @Test
    fun aStrandedTransactionNamesItsPayeeWhileNamesAreShown() = checkStranded(false, pendingTransactionWrite(), "Costco Gas")
}
