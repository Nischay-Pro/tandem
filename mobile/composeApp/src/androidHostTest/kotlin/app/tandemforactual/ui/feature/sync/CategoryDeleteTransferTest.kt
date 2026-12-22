package app.tandemforactual.ui.feature.sync

import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CategoryDeleteTransferTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun record(
        type: String,
        id: String,
        name: String,
        json: String,
    ) = BudgetRecordEntity(
        budgetId = "budget-1",
        recordType = type,
        recordId = id,
        remoteJson = json,
        remoteRevision = "r",
        localJson = null,
        localDeleted = false,
        remoteDeleted = false,
        syncGeneration = "g",
        recordDate = null,
        accountId = null,
        categoryId = null,
        payeeId = null,
        amountMinor = null,
        budgetMonth = null,
        displayName = name,
    )

    private val categories =
        listOf(
            record("category", "phone", "Phone", """{"cat_group":"bills"}"""),
            record("category", "rent", "Rent", """{"cat_group":"bills"}"""),
            record("category", "bonus", "Bonus", """{"cat_group":"income"}"""),
            record("category", "salary", "Salary", """{"cat_group":"income"}"""),
        )
    private val groups =
        listOf(
            record("category_group", "bills", "Bills", """{"is_income":false}"""),
            record("category_group", "income", "Income", """{"is_income":true}"""),
        )

    private fun delete(
        kind: BudgetReorderKind,
        itemId: String,
        targetId: String?,
    ) = QueuedBudgetReorder("budget-1", "scope", kind, itemId, targetId, emptyList(), null)

    private fun describe(moves: List<QueuedBudgetReorder>): List<Pair<String, String>> {
        var described = emptyList<Pair<String, String>>()
        composeTestRule.setContent {
            val session =
                TandemMobileSession(TandemApiClient(), null, { 100L }).apply {
                    categoryRecords = categories
                    categoryGroupRecords = groups
                }
            described =
                moves.map { move ->
                    val name = budgetMutationItemName(move, null, session)
                    budgetMutationChangeTitle(move, name, AppState(), session) to budgetMutationPendingSummary(move, AppState(), session)
                }
        }
        composeTestRule.waitForIdle()
        return described
    }

    @Test
    fun aPendingDeleteSaysWhatItsTransferMovesAsActualDoes() {
        val described =
            describe(
                listOf(
                    delete(BudgetReorderKind.DELETE_CATEGORY, "phone", "rent"),
                    delete(BudgetReorderKind.DELETE_CATEGORY, "bonus", "salary"),
                    delete(BudgetReorderKind.DELETE_CATEGORY_GROUP, "bills", "salary"),
                    delete(BudgetReorderKind.DELETE_CATEGORY, "phone", "gone"),
                ),
            )

        assertEquals(
            listOf(
                "Delete category Phone · moves its transactions and budget to Rent" to
                    "Delete · moves its transactions and budget to Rent",
                "Delete category Bonus · moves its transactions to Salary" to "Delete · moves its transactions to Salary",
                "Delete category group Bills · moves its categories’ transactions and budget to Salary" to
                    "Delete · moves its categories’ transactions and budget to Salary",
                "Delete category Phone · moves its transactions and budget to another category" to
                    "Delete · moves its transactions and budget to another category",
            ),
            described,
        )
    }

    @Test
    fun aDeleteWithoutATransferSaysNothingMore() {
        val described =
            describe(
                listOf(
                    delete(BudgetReorderKind.DELETE_CATEGORY, "phone", null),
                    delete(BudgetReorderKind.DELETE_CATEGORY_GROUP, "bills", null),
                ),
            )

        assertEquals(listOf("Delete category Phone" to "Delete", "Delete category group Bills" to "Delete"), described)
    }

    @Test
    fun onlyDeletesNameATransfer() {
        val move = delete(BudgetReorderKind.MOVE_CATEGORY_TO_GROUP, "phone", "income")
        assertEquals(null, deleteTransferResource(move, income = false))
        assertTrue(isIncomeCategory("bonus", categories, groups))
        assertFalse(isIncomeCategory("phone", categories, groups))
        assertFalse(isIncomeCategory("missing", categories, groups))
    }
}
