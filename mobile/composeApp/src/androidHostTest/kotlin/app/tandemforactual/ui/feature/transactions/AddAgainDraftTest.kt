package app.tandemforactual.ui.feature.transactions

import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.findSplit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AddAgainDraftTest {
    private val parent =
        BudgetRecordEntity(
            budgetId = "budget",
            recordType = "transaction",
            recordId = "parent",
            remoteJson =
                """{"id":"parent","amount":-1239,"payee":"store","notes":"weekly","isParent":true,"subtransactions":[""" +
                    """{"id":"c1","amount":-1000,"category":"groceries","notes":"milk"},""" +
                    """{"id":"c2","amount":-239,"category":"household","payee":"market"}]}""",
            remoteRevision = "revision",
            localJson = null,
            localDeleted = false,
            remoteDeleted = false,
            syncGeneration = "generation",
            recordDate = "2026-12-20",
            accountId = "cash",
            categoryId = null,
            payeeId = "store",
            amountMinor = -1239,
            budgetMonth = null,
            notes = "weekly",
            isParent = true,
        )
    private val names = mapOf("groceries" to "Groceries", "household" to "Household")
    private val format = { minor: Long -> "%.2f".format(minor / 100.0) }

    private fun shown(
        recordId: String,
        payeeId: String = "store",
    ) = AppState().apply {
        selectedTransactionRecordId = recordId
        selectedTransactionAccountId = "cash"
        selectedTransactionAmountMinor = -1000L
        selectedTransactionPayeeId = payeeId
        selectedTransactionPayeeName = "Corner Market"
        selectedTransactionCategoryId = "groceries"
        selectedTransactionCategoryName = "Groceries"
        selectedTransactionNotes = "milk"
        selectedTransactionIsLive = true
    }

    @Test
    fun aSplitIsAddedAgainWithEveryPartFromWhicheverPartIsShown() {
        val state = shown("c1")
        val split = findSplit(listOf(parent), "c1", names::get, format)!!
        val draft = state.addAgainDraft(split)!!

        assertEquals(-1239L, draft.amountMinor)
        assertEquals("store", draft.payeeId)
        assertEquals("Corner Market", draft.payeeName)
        assertEquals("", draft.categoryId)
        assertEquals("weekly", draft.notes)
        assertEquals(
            TransactionSplitDraft(
                listOf(
                    SplitLine(1, "10.00", "groceries", "Groceries", notes = "milk"),
                    SplitLine(2, "2.39", "household", "Household", payeeId = "market"),
                ),
            ),
            draft.split,
        )

        state.applyAddAgain(draft)
        assertEquals("12.39", state.transactionAmount)
        assertEquals("", state.transactionCategory)
        assertEquals(draft.split, state.transactionSplit)
    }

    @Test
    fun aSplitWhosePartHasItsOwnPayeeNamesTheParentsPayee() {
        val split = findSplit(listOf(parent), "c2", names::get, format)!!
        val draft = shown("c2", payeeId = "market").addAgainDraft(split, payeeName = { id -> "Store #$id" })!!
        assertEquals("store", draft.payeeId)
        assertEquals("Store #store", draft.payeeName)
        assertEquals("", shown("c2", payeeId = "market").addAgainDraft(split)!!.payeeName)
    }

    @Test
    fun aSplitWithATransferPartIsNotAddedAgain() {
        val split = findSplit(listOf(parent), "c1", names::get, format)!!
        assertNull(shown("c1").addAgainDraft(split, transferPayee = { it == "market" }))
        assertEquals("store", shown("c1").addAgainDraft(split, transferPayee = { it == "store" })!!.payeeId)
    }

    @Test
    fun aPlainTransactionKeepsItsCategoryAndATransferIsNotAddedAgain() {
        val state = shown("plain")
        val draft = state.addAgainDraft()!!
        assertEquals("groceries", draft.categoryId)
        assertEquals("milk", draft.notes)
        assertNull(draft.split)
        state.transactionSplit = TransactionSplitDraft.start("1.00", "groceries", "Groceries")
        state.applyAddAgain(draft)
        assertNull(state.transactionSplit)
        assertEquals("Groceries", state.transactionCategory)

        assertNull(shown("plain").apply { selectedTransactionIsTransfer = true }.addAgainDraft())
        assertNull(shown("").addAgainDraft())
        assertNull(shown("plain").apply { selectedTransactionAmountMinor = null }.addAgainDraft())
    }
}
