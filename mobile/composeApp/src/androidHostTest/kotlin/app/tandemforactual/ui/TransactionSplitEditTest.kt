package app.tandemforactual.ui

import androidx.compose.runtime.saveable.SaverScope
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.MAX_TRANSACTION_AMOUNT_MINOR_UNITS
import app.tandemforactual.ui.core.session.transactions.SplitEdit
import app.tandemforactual.ui.core.session.transactions.isValid
import app.tandemforactual.ui.core.session.transactions.splitEditPatch
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.NewSplitPart
import app.tandemforactual.ui.core.state.SplitEditLine
import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.findSplit
import app.tandemforactual.ui.core.state.loadSplitForEdit
import app.tandemforactual.ui.core.state.newParts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

class TransactionSplitEditTest {
    private val parentJson =
        """{"id":"tandem:p","amount":-5000,"payee":"store","notes":"weekly","isParent":true,"subtransactions":[""" +
            """{"id":"c1","amount":-3000,"category":"food","notes":"line memo"},{"id":"c2","amount":-2000,"category":"home"}]}"""

    private fun record(
        id: String,
        json: String,
        parent: Boolean = false,
    ) = BudgetRecordEntity(
        budgetId = "budget",
        recordType = "transaction",
        recordId = id,
        remoteJson = json,
        remoteRevision = "revision",
        localJson = null,
        localDeleted = false,
        remoteDeleted = false,
        syncGeneration = "generation",
        recordDate = "2026-11-24",
        accountId = "checking",
        categoryId = null,
        payeeId = "store",
        amountMinor = -5000,
        budgetMonth = null,
        notes = "weekly",
        isParent = parent,
    )

    private val records =
        listOf(
            record("tandem:p", parentJson, parent = true),
            record("c1", """{"id":"c1","amount":-3000,"category":"food","isChild":true}"""),
            record("plain", """{"id":"plain","amount":-100}"""),
        )
    private val names = mapOf("food" to "Food", "home" to "Home")
    private val format = { minor: Long -> "%.2f".format(minor / 100.0) }
    private val parse = { text: String -> text.toBigDecimalOrNull()?.movePointRight(2)?.toLong() }

    @Test
    fun findsTheWholeSplitFromAnyPart() {
        val fromChild = findSplit(records, "c1", names::get, format)!!
        assertEquals("tandem:p", fromChild.parent.recordId)
        assertEquals(
            listOf(SplitLine(1, "30.00", "food", "Food", "c1", notes = "line memo"), SplitLine(2, "20.00", "home", "Home", "c2")),
            fromChild.lines,
        )
        assertEquals(fromChild, findSplit(records, "tandem:p", names::get, format))
        assertNull(findSplit(records, "plain", names::get, format))
        assertNull(findSplit(listOf(record("tandem:p", """{"subtransactions":[]}""", parent = true)), "tandem:p", names::get, format))

        val queuedCreate =
            record("tandem:p", parentJson, parent = false).copy(
                remoteJson = null,
                remoteRevision = null,
                localJson = parentJson,
            )
        val fromQueuedCreate = findSplit(listOf(queuedCreate), "tandem:p", names::get, format)!!
        assertEquals("tandem:p", fromQueuedCreate.parent.recordId)
        assertEquals(fromChild.lines, fromQueuedCreate.lines)
    }

    @Test
    fun aPartKeepsItsNotesAndOnlyAPayeeOfItsOwn() {
        val json =
            """{"id":"p","amount":-5000,"payee":"store","subtransactions":[""" +
                """{"id":"c1","amount":-3000,"category":"food","payee":"market","notes":"milk"},""" +
                """{"id":"c2","amount":-2000,"category":"home","payee":"store"}]}"""
        val split = findSplit(listOf(record("p", json, parent = true)), "p", names::get, format)!!
        assertEquals(listOf("market", null), split.lines.map { it.payeeId })
        assertEquals(listOf("milk", ""), split.lines.map { it.notes })
        val draft = TransactionSplitDraft(split.lines)
        assertEquals(draft, TransactionSplitDraft.decode(draft.encode()))
        assertEquals(
            listOf(NewSplitPart(-3000, "food", "milk", "market"), NewSplitPart(-2000, "home")),
            draft.newParts(parse, income = false),
        )
    }

    @Test
    fun aSplitThatTotalsZeroKeepsThePartsSigns() {
        val moved =
            """{"id":"z","amount":0,"subtransactions":[{"id":"c1","amount":-1000,"category":"food"},""" +
                """{"id":"c2","amount":1000,"category":"home"}]}"""
        val split = findSplit(listOf(record("z", moved, parent = true).copy(amountMinor = 0)), "z", names::get, format)!!
        val state = AppState()
        loadSplitForEdit(state, split, "Store", format)
        val income = state.transactionType == INCOME

        assertEquals(
            listOf(SplitEditLine("c1", -1000, "food"), SplitEditLine("c2", 1000, "home")),
            state.transactionSplit!!.editedLines(parse, income),
        )
        assertEquals(
            listOf(SplitEditLine("c1", -3000, "food"), SplitEditLine("c2", 1000, "home")),
            state.transactionSplit!!.setAmount(1, "30.00").editedLines(parse, income),
        )
    }

    @Test
    fun mixedSignSplitsLoadBalancedAndSaveWithTheirOwnSigns() {
        val purchase =
            """{"id":"p","amount":-5000,"subtransactions":[{"id":"c1","amount":-8000,"category":"food"},""" +
                """{"id":"c2","amount":3000,"category":"home"}]}"""
        val split = findSplit(listOf(record("p", purchase, parent = true)), "p", names::get, format)!!
        assertEquals(listOf("80.00", "-30.00"), split.lines.map { it.amountText })
        val draft = TransactionSplitDraft(split.lines)
        assertEquals(0L, draft.remaining(5000, parse))
        assertTrue(draft.isReady(5000, parse))
        assertEquals(
            listOf(SplitEditLine("c1", -8000, "food"), SplitEditLine("c2", 3000, "home")),
            draft.editedLines(parse, income = false),
        )

        val refund =
            """{"id":"r","amount":2000,"subtransactions":[{"id":"c1","amount":5000,"category":"food"},""" +
                """{"id":"c2","amount":-3000,"category":"home"}]}"""
        val refundSplit = findSplit(listOf(record("r", refund, parent = true).copy(amountMinor = 2000)), "r", names::get, format)!!
        assertEquals(listOf("50.00", "-30.00"), refundSplit.lines.map { it.amountText })
        assertEquals(
            listOf(SplitEditLine("c1", 5000, "food"), SplitEditLine("c2", -3000, "home")),
            TransactionSplitDraft(refundSplit.lines).editedLines(parse, income = true),
        )
    }

    @Test
    fun aPartThatMovesMoneyToABudgetAccountNeedsNoCategory() {
        val json =
            """{"id":"p","amount":-5000,"payee":"store","subtransactions":[""" +
                """{"id":"c1","amount":-3000,"category":"food"},{"id":"c2","amount":-1500,"payee":"to-savings"},""" +
                """{"id":"c3","amount":-500,"payee":null,"category":"home"}]}"""
        val asked = mutableListOf<String?>()
        val split =
            findSplit(listOf(record("p", json, parent = true)), "p", names::get, format) { payeeId ->
                asked += payeeId
                "Savings".takeIf { payeeId == "to-savings" }
            }!!
        assertEquals(listOf("store", "to-savings", null), asked)
        assertEquals(listOf(false, true, false), split.lines.map { it.budgetTransfer })
        assertEquals(listOf("Food", "Savings", "Home"), split.lines.map { it.categoryName })
        val draft = TransactionSplitDraft(split.lines)
        assertTrue(draft.isReady(5000, parse))
        assertEquals(draft, TransactionSplitDraft.decode(draft.encode()))
        val lines = draft.editedLines(parse, income = false)
        assertEquals(
            listOf(SplitEditLine("c1", -3000, "food"), SplitEditLine("c2", -1500, null), SplitEditLine("c3", -500, "home")),
            lines,
        )
        val patch = splitEditPatch(Json.parseToJsonElement(json).jsonObject, SplitEdit("p", lines, -5000, "", "store"))
        assertEquals(JsonNull, (patch["subtransactions"] as JsonArray)[1].jsonObject["category"])
        assertFalse(TransactionSplitDraft(split.lines.map { it.copy(budgetTransfer = false) }).isReady(5000, parse))
    }

    @Test
    fun loadsTheParentIntoTheEditForm() {
        val state = AppState()
        val split = findSplit(records, "c1", names::get, format)!!
        loadSplitForEdit(state, split, "Store", format)
        assertEquals("tandem:p", state.selectedTransactionRecordId)
        assertEquals(-5000, state.selectedTransactionAmountMinor)
        assertEquals("50.00", state.transactionAmount)
        assertEquals("weekly", state.transactionNotes)
        assertEquals("Store", state.transactionPayee)
        assertEquals("", state.newTransactionCategoryId)
        assertEquals(TransactionSplitDraft(split.lines), state.transactionSplit)
        assertEquals(state.transactionSplit, state.selectedTransactionSplit)
        assertEquals("Spending", state.transactionType)
    }

    @Test
    fun editingAnIncomeSplitFromASpendingLineKeepsItIncome() {
        val paycheck =
            """{"id":"pay","amount":300000,"subtransactions":[{"id":"salary","amount":350000,"category":"food"},""" +
                """{"id":"tax","amount":-50000,"category":"home"}]}"""
        val split = findSplit(listOf(record("pay", paycheck, parent = true).copy(amountMinor = 300000)), "tax", names::get, format)!!
        val state = AppState().apply { transactionType = "Spending" }
        loadSplitForEdit(state, split, "Employer", format)
        assertEquals("Income", state.transactionType)
        assertEquals(
            listOf(SplitEditLine("salary", 350000, "food"), SplitEditLine("tax", -50000, "home")),
            state.transactionSplit!!.editedLines(parse, income = state.transactionType == "Income"),
        )
    }

    @Test
    fun splitDraftsSurviveSavedInstanceState() {
        val state = AppState()
        loadSplitForEdit(state, findSplit(records, "c1", names::get, format)!!, "Store", format)
        state.transactionSplit = state.transactionSplit!!.setAmount(2, "25.00").choosingCategoryFor(2)
        val restored = AppState.Saver.restore(with(AppState.Saver) { SaverScope { true }.save(state) }!!)!!
        assertEquals(state.transactionSplit, restored.transactionSplit)
        assertEquals(state.selectedTransactionSplit, restored.selectedTransactionSplit)

        val unsplit = AppState.Saver.restore(with(AppState.Saver) { SaverScope { true }.save(AppState()) }!!)!!
        assertNull(unsplit.transactionSplit)
        assertNull(unsplit.selectedTransactionSplit)
        assertNull(TransactionSplitDraft.decode("not json"))
        assertNull(TransactionSplitDraft.decode("{}"))
        assertEquals(
            TransactionSplitDraft(listOf(SplitLine(3))),
            TransactionSplitDraft.decode("""{"lines":[{"key":3},{"amount":"1"},4]}"""),
        )
    }

    @Test
    fun sendsTheLinesAndOnlyTheParentFieldsThatChanged() {
        val base = Json.parseToJsonElement(parentJson).jsonObject
        val lines =
            TransactionSplitDraft(listOf(SplitLine(1, "30", "food", id = "c1"), SplitLine(2, "25", "home")))
                .editedLines(parse, income = false)
        assertEquals(listOf(SplitEditLine("c1", -3000, "food"), SplitEditLine(null, -2500, "home")), lines)
        val patch = splitEditPatch(base, SplitEdit("tandem:p", lines, -5500, "weekly", "store"))
        assertEquals(setOf("subtransactions", "amount"), patch.keys)
        assertEquals(JsonPrimitive(-5500), patch["amount"])
        val patchedLines = patch["subtransactions"] as JsonArray
        assertEquals(JsonPrimitive("line memo"), patchedLines[0].jsonObject["notes"])
        assertNull(patchedLines[1].jsonObject["notes"])

        val unsplit = splitEditPatch(base, SplitEdit("tandem:p", emptyList(), -5000, " ", "other", unsplitCategoryId = "food"))
        assertEquals(setOf("subtransactions", "notes", "payee", "category"), unsplit.keys)
        assertEquals(JsonNull, unsplit["notes"])
        assertEquals(JsonPrimitive("food"), unsplit["category"])
    }

    @Test
    fun splittingACategorizedTransactionClearsTheParentsCategory() {
        val base = Json.parseToJsonElement("""{"amount":-1000,"category":"food"}""").jsonObject
        val lines = listOf(SplitEditLine(null, -600, "food"), SplitEditLine(null, -400, "home"))

        assertEquals(JsonNull, splitEditPatch(base, SplitEdit("p", lines, -1000, "", null))["category"])
        assertNull(splitEditPatch(JsonObject(base - "category"), SplitEdit("p", lines, -1000, "", null))["category"])
    }

    @Test
    fun aSplitMustBeNonZeroWithinTheLimitAndAddUp() {
        val lines = listOf(SplitEditLine(null, -600, "food"), SplitEditLine(null, -400, "home"))

        assertTrue(SplitEdit("p", lines, -1000, "", null).isValid())
        assertTrue(SplitEdit("p", emptyList(), -1000, "", null, unsplitCategoryId = "food").isValid())
        assertFalse(SplitEdit("p", lines, -900, "", null).isValid())
        assertFalse(SplitEdit("p", lines + SplitEditLine(null, 0, "fun"), -1000, "", null).isValid())
        assertFalse(SplitEdit("p", emptyList(), 0, "", null).isValid())
        assertFalse(SplitEdit("p", emptyList(), Long.MIN_VALUE, "", null).isValid())
        assertFalse(SplitEdit("p", emptyList(), MAX_TRANSACTION_AMOUNT_MINOR_UNITS + 1, "", null).isValid())
    }

    @Test
    fun anOffBudgetSplitKeepsItsLinesAndWritesNullForBlankCategories() {
        val json =
            """{"id":"tandem:q","amount":-6500,"payee":"store","isParent":true,"subtransactions":[""" +
                """{"id":"c1","amount":-4000,"category":null},{"id":"c2","amount":-2500,"category":null}]}"""
        val lines = listOf(SplitEditLine("c1", -4000, ""), SplitEditLine("c2", -2500, ""))

        val patch = splitEditPatch(Json.parseToJsonElement(json).jsonObject, SplitEdit("tandem:q", lines, -6500, "Statement fee", "bank"))

        val written = patch["subtransactions"] as JsonArray
        assertEquals(listOf("c1", "c2"), written.map { (it.jsonObject["id"] as JsonPrimitive).content })
        assertEquals(listOf(JsonNull, JsonNull), written.map { it.jsonObject["category"] })
        assertNull(patch["amount"])
        assertEquals(JsonPrimitive("Statement fee"), patch["notes"])
        assertEquals(JsonPrimitive("bank"), patch["payee"])
    }
}
