package app.tandemforactual.ui

import app.tandemforactual.ui.core.state.SplitLine
import app.tandemforactual.ui.core.state.TransactionSplitDraft
import app.tandemforactual.ui.core.state.finishAmount
import app.tandemforactual.ui.core.state.wholeLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TransactionSplitDraftTest {
    private val parse = { text: String -> text.toBigDecimalOrNull()?.movePointRight(2)?.toLong() }

    @Test
    fun startsWithTheWholeAmountAndBalancesAsLinesChange() {
        var draft = TransactionSplitDraft.start("50.00", "groceries", "Groceries")
        assertEquals(listOf(SplitLine(1, "50.00", "groceries", "Groceries"), SplitLine(2)), draft.lines)
        assertEquals(0, draft.remaining(5_000, parse))
        assertFalse(draft.isReady(5_000, parse), "the second line has no amount or category")

        draft = draft.setAmount(1, "30").setAmount(2, "20").choosingCategoryFor(2)
        assertEquals(2, draft.pickingLineKey)
        draft = draft.pickCategory("home", "Home")
        assertNull(draft.pickingLineKey)
        assertEquals("Home", draft.lines[1].categoryName)
        assertTrue(draft.isReady(5_000, parse))
        assertEquals(listOf(-3_000L to "groceries", -2_000L to "home"), draft.signedLines(parse, income = false))
        assertEquals(listOf(3_000L to "groceries", 2_000L to "home"), draft.signedLines(parse, income = true))
    }

    @Test
    fun aNegativeLineRunsAgainstTheTransaction() {
        val draft =
            TransactionSplitDraft(
                listOf(SplitLine(1, "60", "groceries", "Groceries"), SplitLine(2, "-10", "home", "Home")),
            )
        assertEquals(0, draft.remaining(5_000, parse))
        assertTrue(draft.isReady(5_000, parse))
        assertEquals(listOf(-6_000L to "groceries", 1_000L to "home"), draft.signedLines(parse, income = false))
        assertEquals(listOf(6_000L to "groceries", -1_000L to "home"), draft.signedLines(parse, income = true))
        assertFalse(draft.isReady(7_000, parse))
    }

    @Test
    fun refusesUnevenOrEmptySplits() {
        val draft =
            TransactionSplitDraft
                .start(
                    "30",
                    "groceries",
                    "Groceries",
                ).setAmount(2, "10")
                .choosingCategoryFor(2)
                .pickCategory("home", "Home")
        assertEquals(1_000, draft.remaining(5_000, parse))
        assertFalse(draft.isReady(5_000, parse))
        assertTrue(draft.isReady(4_000, parse))

        val added = draft.addLine()
        assertEquals(3, added.lines.last().key)
        assertEquals("", added.lines.last().amountText, "a new part starts at zero, as in Actual")
        assertEquals(1_000, added.remaining(5_000, parse))
        assertFalse(added.isReady(5_000, parse), "the new line has no category")
        assertFalse(draft.setAmount(2, "nope").isReady(4_000, parse))
        assertFalse(draft.setAmount(1, "40").setAmount(2, "0").isReady(4_000, parse))
        assertEquals(listOf(-3_000L to "groceries", 0L to "home"), draft.setAmount(2, "").signedLines(parse, income = false))
        assertEquals(
            1,
            TransactionSplitDraft(emptyList())
                .addLine()
                .lines
                .single()
                .key,
        )
    }

    @Test
    fun removingAPartKeepsTheOthersAndLeavesItsAmountToAssign() {
        val draft = TransactionSplitDraft(listOf(SplitLine(1, "6", "groceries", "Groceries"), SplitLine(2, "4", "home", "Home")))

        val left = assertNotNull(draft.removeLine(2))
        assertEquals(listOf(SplitLine(1, "6", "groceries", "Groceries")), left.lines)
        assertEquals(500, left.remaining(1_100, parse))
        assertFalse(left.isReady(1_100, parse))
        assertTrue(left.setAmount(1, "11").isReady(1_100, parse), "Actual keeps a split with one part")
        assertNull(left.removeLine(1))
        assertFalse(TransactionSplitDraft(emptyList()).isReady(0, parse))
    }

    @Test
    fun onlyAPartWithTheWholeAmountGivesItsCategoryToTheTransaction() {
        val start = TransactionSplitDraft.start("11", "groceries", "Groceries")
        assertEquals("groceries", start.wholeLine(1_100, parse)?.categoryId)
        assertEquals("groceries", start.setAmount(1, "").wholeLine(1_100, parse)?.categoryId)
        assertNull(start.setAmount(1, "6").wholeLine(1_100, parse))
        assertNull(start.setAmount(1, "6").setAmount(2, "5").wholeLine(1_100, parse))
        assertNull(TransactionSplitDraft(emptyList()).wholeLine(1_100, parse))
    }

    @Test
    fun finishingAPartFormatsOnlyThatPart() {
        val format = { minor: Long -> "%.2f".format(minor / 100.0) }
        val draft = TransactionSplitDraft.start("30.00", "groceries", "Groceries").setAmount(1, "18")

        val finished = draft.finishAmount(1, parse, format)
        assertEquals(listOf("18.00", ""), finished.lines.map { it.amountText })

        val untouched = draft.setAmount(1, "").finishAmount(1, parse, format)
        assertEquals(listOf("", ""), untouched.lines.map { it.amountText })

        val unreadable = draft.setAmount(1, "nope").finishAmount(1, parse, format)
        assertEquals(listOf("nope", ""), unreadable.lines.map { it.amountText })
    }
}
