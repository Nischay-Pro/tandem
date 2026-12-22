package app.tandemforactual.data.store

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

class BulkTransactionEditsTest {
    private fun body(json: String): JsonObject = Json.parseToJsonElement(json).jsonObject

    private fun target(
        id: String,
        json: String,
        parent: BulkTarget? = null,
    ) = BulkTarget(id, body("""{"id":"$id",$json}"""), parent)

    private val split = target("split", """"account":"checking","cleared":false,"isParent":true,"category":null""")
    private val lineA = target("a", """"account":"checking","isChild":true,"category":"food"""", split)
    private val lineB = target("b", """"account":"checking","isChild":true,"category":"rent"""", split)
    private val plain = target("t", """"account":"checking","amount":-500,"cleared":true,"category":"food","notes":"lunch"""")
    private val reconciled = target("r", """"account":"checking","amount":-500,"cleared":false,"reconciled":true""")
    private val transfer = target("x", """"account":"checking","payee":"to-savings","category":null""")
    private val toBrokerage = target("y", """"account":"checking","payee":"to-brokerage","category":null""")
    private val context =
        BulkEditContext(
            offBudgetAccounts = setOf("brokerage"),
            transferAccountByPayee = mapOf("to-savings" to "savings", "to-brokerage" to "brokerage"),
        )

    private fun plan(
        edit: BulkTransactionEdit,
        vararg selected: BulkTarget,
    ) = planBulkEdit(selected.toList(), edit, context)

    private fun BulkEditPlan.fields() = changes.associate { (target, fields) -> target.id to fields }

    @Test
    fun categoriesSkipSplitsOffBudgetAccountsAndTransfersBetweenBudgetAccounts() {
        val offBudget = target("o", """"account":"brokerage","category":null""")
        val result = plan(BulkTransactionEdit.SetCategory("bills"), lineA, split, plain, transfer, toBrokerage, offBudget)
        assertEquals(setOf("a", "t", "y"), result.fields().keys)
        assertEquals(JsonPrimitive("bills"), result.fields().getValue("y")["category"])
        assertEquals(3, result.skipped)
        val bought = target("b1", """"account":"checking","payee":"cafe","category":null""")
        assertEquals(setOf("b1"), plan(BulkTransactionEdit.SetCategory("bills"), bought).fields().keys)
        assertEquals(JsonNull, plan(BulkTransactionEdit.SetCategory(null), plain).fields().getValue("t")["category"])
        assertEquals(1, planBulkEdit(listOf(plain), BulkTransactionEdit.SetCategory("food")).skipped)
    }

    @Test
    fun onlyATransferThatLeavesTheBudgetHasACategory() {
        assertTrue(transactionTakesCategory(inOffBudgetAccount = false, transferToOffBudget = null))
        assertTrue(transactionTakesCategory(inOffBudgetAccount = false, transferToOffBudget = true))
        assertFalse(transactionTakesCategory(inOffBudgetAccount = false, transferToOffBudget = false))
        assertFalse(transactionTakesCategory(inOffBudgetAccount = true, transferToOffBudget = null))
        assertFalse(transactionTakesCategory(inOffBudgetAccount = true, transferToOffBudget = false))
    }

    @Test
    fun clearedAndAccountBelongToTheSplitAndSkipReconciledOrUnchangedOnes() {
        val cleared = plan(BulkTransactionEdit.SetCleared(true), lineA, lineB, reconciled, plain)
        assertEquals(mapOf("split" to JsonObject(mapOf("cleared" to JsonPrimitive(true)))), cleared.fields())
        assertEquals(2, cleared.skipped)
        assertTrue(bulkClearedValue(listOf(lineA, plain)))
        assertFalse(bulkClearedValue(listOf(plain)))
        assertEquals(1, bulkReconciledCount(listOf(reconciled, plain, lineA, lineB)))

        val moved = plan(BulkTransactionEdit.MoveToAccount("brokerage"), lineA, plain, transfer, toBrokerage).fields()
        assertEquals(setOf("account", "reconciled"), moved.getValue("split").keys)
        assertEquals(JsonNull, moved.getValue("t")["category"])
        assertEquals(setOf("split", "t", "x"), moved.keys)
        assertTrue(plan(BulkTransactionEdit.MoveToAccount("checking"), plain).changes.isEmpty())
        assertEquals(setOf("account", "reconciled"), plan(BulkTransactionEdit.MoveToAccount("savings"), plain).fields().getValue("t").keys)
    }

    @Test
    fun severalEditsBecomeOneSetOfFieldsForEachTransaction() {
        val result =
            planBulkEdits(
                listOf(lineA, plain),
                listOf(BulkTransactionEdit.SetCategory("bills"), BulkTransactionEdit.SetCleared(false)),
                context,
            )
        val fields = result.fields()
        assertEquals(setOf("a", "t"), fields.keys)
        assertEquals(setOf("category", "cleared"), fields.getValue("t").keys)
        assertEquals(JsonPrimitive("bills"), fields.getValue("a")["category"])
        assertEquals(1, result.skipped)

        val again =
            planBulkEdits(
                listOf(plain),
                listOf(BulkTransactionEdit.SetCategory("food"), BulkTransactionEdit.AddTag("#work"), BulkTransactionEdit.AddTag("#home")),
            )
        assertEquals(JsonPrimitive("lunch #work #home"), again.fields().getValue("t")["notes"])
        assertEquals(setOf("notes"), again.fields().getValue("t").keys)
        assertEquals(BulkEditPlan(emptyList(), 1), planBulkEdits(listOf(plain), listOf(BulkTransactionEdit.SetCategory("food"))))
    }

    @Test
    fun payeesSchedulesAndTagsApplyToEachLine() {
        val payee = plan(BulkTransactionEdit.SetPayee("cafe"), lineA, lineB).fields()
        assertEquals(setOf("a", "b"), payee.keys)
        assertEquals(JsonPrimitive("sched"), plan(BulkTransactionEdit.LinkSchedule("sched"), plain).fields().getValue("t")["schedule"])
        assertEquals(JsonPrimitive("lunch #work"), plan(BulkTransactionEdit.AddTag("#work"), plain).fields().getValue("t")["notes"])
        val tagged = target("n", """"notes":"#work"""")
        assertEquals(JsonNull, plan(BulkTransactionEdit.RemoveTag("work"), tagged).fields().getValue("n")["notes"])
        assertEquals(emptySet(), plan(BulkTransactionEdit.RemoveTag("work"), target("c", """"notes":"#Work"""")).fields().keys)
    }

    @Test
    fun approvingTakesTheUnreviewedTagOutOfEachTaggedTransaction() {
        val waiting = target("w", """"notes":"Coffee #unreviewed"""")
        val onlyTag = target("o", """"notes":"#unreviewed"""")
        val result = plan(BulkTransactionEdit.MarkReviewed, waiting, onlyTag, plain, transfer)
        assertEquals(JsonPrimitive("Coffee"), result.fields().getValue("w")["notes"])
        assertEquals(JsonPrimitive(""), result.fields().getValue("o")["notes"])
        assertEquals(setOf("w", "o"), result.fields().keys)
        assertEquals(2, result.skipped)
    }

    @Test
    fun tagsAreAddedOnceAndRemovedWherePresent() {
        assertEquals("#work", addNoteTag(null, "work"))
        assertEquals("#work", addNoteTag("  ", "#work"))
        assertEquals("lunch #work", addNoteTag("lunch ", "work"))
        assertEquals("lunch #work", addNoteTag("lunch #work", "work"))
        assertEquals("lunch #Work #work", addNoteTag("lunch #Work", "work"))
        assertEquals("lunch #a.b #a", addNoteTag("lunch #a.b", "a"))
        assertEquals("#x#a", addNoteTag("#x#a", "a"))
        assertEquals("lunch", addNoteTag("lunch", "two words"))
        assertEquals("lunch", addNoteTag("lunch", "##"))
        assertNull(noteTagName("  "))
        assertNull(noteTagName("a\uFEFFb"))
        assertEquals("a\u0085b", noteTagName("\uFEFF#a\u0085b\u3000"))
        assertEquals("lunch with team", removeNoteTag("lunch #work with #work team", "work"))
        assertEquals("lunch #workday", removeNoteTag("lunch #workday", "work"))
        assertEquals("lunch#next", removeNoteTag("lunch#work#next", "work"))
        assertEquals("lunch #Work", removeNoteTag("lunch #Work #work", "work"))
        assertEquals("lunch rest #work\u0085", removeNoteTag("lunch #work\uFEFFrest #work\u0085", "work"))
        assertEquals("a  b\n", removeNoteTag("a  b\n", "work"))
        assertEquals("lunch\u001C #work", addNoteTag("lunch\u001C", "work"))
        assertNull(removeNoteTag(null, "work"))
        assertEquals("lunch", removeNoteTag("lunch", ""))
    }

    @Test
    fun mergeKeepsTheImportedOneAndFillsItsGaps() {
        val manual =
            target("m", """"amount":-500,"payee":"cafe","category":null,"notes":"receipt","cleared":true,"reconciled":false""")
        val bank =
            target(
                "k",
                """"amount":-500,"importedId":"bank-1","payee":null,"category":"food","notes":null,"cleared":false,"reconciled":false""",
            )
        val plan = checkNotNull(planBulkMerge(listOf(manual, bank)).first)
        assertEquals("k", plan.keep.id)
        assertEquals("m", plan.drop.id)
        assertEquals(
            JsonObject(mapOf("payee" to JsonPrimitive("cafe"), "notes" to JsonPrimitive("receipt"), "cleared" to JsonPrimitive(true))),
            plan.keepFields,
        )
        val file = target("f", """"amount":-500,"importedPayee":"CAFE 123"""")
        assertEquals("f", planBulkMerge(listOf(manual, file)).first?.keep?.id)
        val earlier = target("e", """"amount":-500,"importedId":"tandem:00000000-0000-4000-8000-000000000001"""")
        assertEquals("k", planBulkMerge(listOf(earlier, bank)).first?.keep?.id)
        assertEquals("m", planBulkMerge(listOf(manual, earlier)).first?.keep?.id)
        val hashed = target("h", """"amount":-500,"importedId":"tandem-import-0123456789abcdef-1"""")
        assertEquals("k", planBulkMerge(listOf(hashed, bank)).first?.keep?.id)
        assertEquals("m", planBulkMerge(listOf(manual, target("n", """"amount":-500"""))).first?.keep?.id)
        assertEquals("k", planBulkMerge(listOf(bank, file)).first?.keep?.id)

        assertEquals(BulkMergeIssue.NOT_TWO, planBulkMerge(listOf(manual)).second)
        assertEquals(BulkMergeIssue.AMOUNTS_DIFFER, planBulkMerge(listOf(manual, target("z", """"amount":-1"""))).second)
        assertEquals(BulkMergeIssue.SPLIT, planBulkMerge(listOf(manual, target("c", """"amount":-500,"isChild":true"""))).second)
        assertEquals(BulkMergeIssue.SPLIT, planBulkMerge(listOf(manual, target("l", """"amount":-500""", split))).second)
    }

    @Test
    fun duplicatesCopyEachSplitOnceAndOneSideOfATransfer() {
        val other = target("o", """"transferId":"x"""")
        val linked = target("x2", """"transferId":"q"""")
        val counterpartOfLinked = target("q", """"transferId":"x2"""")
        val sources = bulkDuplicateSources(listOf(lineA, lineB, plain, transfer, other, linked, counterpartOfLinked))
        assertEquals(listOf("split", "t", "x", "x2"), sources.map { it.id })

        val copy = bulkDuplicatePatch(plain.body)
        assertEquals(setOf("account", "amount", "date", "payee", "category", "notes", "cleared"), copy.keys)
        assertEquals(JsonPrimitive(true), plain.body["cleared"])
        assertEquals(JsonPrimitive(false), copy["cleared"])
        val lines = Json.parseToJsonElement("""[{"id":"a","amount":-300,"category":"food"},{"id":"b","amount":-200,"notes":"n"}]""")
        val splitCopy = bulkDuplicatePatch(JsonObject(split.body + ("subtransactions" to lines)))
        assertEquals(JsonNull, splitCopy["category"])
        assertEquals(JsonPrimitive(false), splitCopy["cleared"])
        assertEquals(setOf("amount", "category", "notes"), (splitCopy["subtransactions"] as JsonArray)[0].jsonObject.keys)
    }

    @Test
    fun bulkWritesCarryTheirActionInTheirKey() {
        val key = bulkIdempotencyKey("group-1", "op-1")
        assertEquals("group-1", bulkGroupOf(key))
        assertNull(bulkGroupOf("op-1"))
        assertNull(bulkGroupOf("bulk::op-1"))
        assertNull(bulkGroupOf("bulk:only"))
    }
}
