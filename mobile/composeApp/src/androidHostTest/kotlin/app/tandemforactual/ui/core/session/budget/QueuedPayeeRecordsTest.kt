package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class QueuedPayeeRecordsTest {
    private fun payee(
        id: String,
        name: String,
        budgetId: String = "budget",
    ) = BudgetRecordEntity(
        budgetId = budgetId,
        recordType = "payee",
        recordId = id,
        remoteJson = """{"id":"$id","name":"$name"}""",
        remoteRevision = "r1",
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

    private fun move(
        kind: BudgetReorderKind,
        id: String,
        name: String? = null,
        budgetId: String = "budget",
    ) = QueuedBudgetReorder(budgetId, "payees", kind, id, null, emptyList(), null, name = name)

    private val records = listOf(payee("a", "Pay56A"), payee("b", "Other"), payee("c", "Elsewhere", budgetId = "other-budget"))

    @Test
    fun withoutQueuedPayeeEditsTheRecordsComeBackUntouched() {
        assertSame(records, queuedPayeeRecords(records, listOf(move(BudgetReorderKind.CREATE_PAYEE, "x", "New"))))
    }

    @Test
    fun aQueuedRenameShowsTheNewNameAndTheLastOneWins() {
        val shown =
            queuedPayeeRecords(
                records,
                listOf(
                    move(BudgetReorderKind.RENAME_PAYEE, "a", "First"),
                    move(BudgetReorderKind.RENAME_PAYEE, "a", "Pay56AC"),
                    move(BudgetReorderKind.RENAME_PAYEE, "c", "Wrong budget", budgetId = "budget"),
                    move(BudgetReorderKind.RENAME_PAYEE, "b", null),
                ),
            )

        assertEquals(listOf("Pay56AC", "Other", "Elsewhere"), shown.map { it.recordName() })
        assertEquals("Pay56AC", shown.first().recordBody()?.stringValue("name"))
    }

    @Test
    fun aRefusedRenameShowsTheOldNameAgainBecauseItLeavesTheQueue() {
        val queued = listOf(move(BudgetReorderKind.RENAME_PAYEE, "a", "Pay56AC"))
        assertEquals("Pay56AC", queuedPayeeRecords(records, queued).first().recordName())
        assertEquals("Pay56A", queuedPayeeRecords(records, emptyList()).first().recordName())
    }

    @Test
    fun aQueuedDeleteLeavesThePayeeOut() {
        val shown = queuedPayeeRecords(records, listOf(move(BudgetReorderKind.DELETE_PAYEE, "a")))

        assertEquals(listOf("b", "c"), shown.map { it.recordId })
    }
}
