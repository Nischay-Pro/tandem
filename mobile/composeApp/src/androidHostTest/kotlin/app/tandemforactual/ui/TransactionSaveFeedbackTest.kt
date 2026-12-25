package app.tandemforactual.ui

import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.transactions.CategoryEntry
import app.tandemforactual.ui.core.session.transactions.balanceAfterSave
import app.tandemforactual.ui.core.session.transactions.categoryChange
import app.tandemforactual.ui.core.session.transactions.categoryMonthBalance
import app.tandemforactual.ui.core.session.transactions.categorySaveFeedback
import app.tandemforactual.ui.core.session.transactions.mainCategory
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_dot_pair
import app.tandemforactual.ui.generated.resources.session_save_across_categories
import app.tandemforactual.ui.generated.resources.session_save_in_month
import app.tandemforactual.ui.generated.resources.session_save_includes_waiting
import app.tandemforactual.ui.generated.resources.session_save_left
import app.tandemforactual.ui.generated.resources.session_save_over_budget
import app.tandemforactual.ui.generated.resources.session_save_over_by
import app.tandemforactual.ui.generated.resources.session_save_saved
import app.tandemforactual.ui.generated.resources.session_save_this_month
import app.tandemforactual.ui.generated.resources.session_save_within_budget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TransactionSaveFeedbackTest {
    private fun month(balance: Long) =
        """{"month":"2026-11","categoryGroups":[{"id":"g","categories":[{"id":"food","balance":$balance},{"id":"fuel","balance":0}]}]}"""

    private fun format(minor: Long) = "₹${minor / 100}"

    @Test
    fun readsTheCategoryBalanceFromTheMonth() {
        assertEquals(124_000L, categoryMonthBalance(month(124_000), "food"))
        assertNull(categoryMonthBalance(month(1), "rent"))
        assertNull(categoryMonthBalance("not json", "food"))
        assertNull(categoryMonthBalance(null, "food"))
    }

    @Test
    fun usesTheSyncedMonthOnceItChanged() {
        assertEquals(90_000L to false, balanceAfterSave("food", month(100_000), month(90_000), -10_000))
    }

    @Test
    fun addsTheChangeWhileItWaitsToSync() {
        assertEquals(90_000L to true, balanceAfterSave("food", month(100_000), month(100_000), -10_000))
        assertEquals(90_000L to true, balanceAfterSave("food", month(100_000), null, -10_000))
        assertEquals(100_000L to false, balanceAfterSave("food", month(100_000), month(100_000), 0))
        assertNull(balanceAfterSave("rent", month(100_000), month(100_000), -10_000))
    }

    @Test
    fun changeIsTheNewAmountLessTheOldInThatMonth() {
        val before = listOf(CategoryEntry("food", "2026-11", -5_000))
        val after = listOf(CategoryEntry("food", "2026-11", -8_000), CategoryEntry("food", "2026-12", -1_000))
        assertEquals(-3_000L, categoryChange("food", "2026-11", before, after))
        assertEquals(5_000L, categoryChange("food", "2026-11", before, emptyList()))
        assertEquals(0L, categoryChange("fuel", "2026-11", before, after))
    }

    @Test
    fun aSplitReportsItsLargestCategoryAndCountsTheRest() {
        val split =
            listOf(
                CategoryEntry("food", "2026-11", -2_000),
                CategoryEntry("fuel", "2026-11", -6_000),
                CategoryEntry("food", "2026-11", -1_000),
                CategoryEntry("home", "2026-11", -500),
                CategoryEntry("", "2026-11", -100),
            )
        val (main, others) = mainCategory(split)!!
        assertEquals("fuel", main.categoryId)
        assertEquals(2, others)
        assertNull(mainCategory(emptyList()))
        assertNull(mainCategory(listOf(CategoryEntry("", "2026-11", -1))))
    }

    @Test
    fun saysWhatIsLeftOrHowFarOverInWords() {
        val thisMonth = uiText(Res.string.session_save_this_month)
        val left = categorySaveFeedback("Groceries", 0, 124_000, false, false, thisMonth, ::format)
        assertEquals(uiText(Res.string.session_save_saved), left.title)
        assertEquals(uiText(Res.string.session_save_left, named("Groceries"), "₹1240", thisMonth), left.text)
        assertEquals(false, left.over)
        assertNull(left.detail)
        val october = uiText(Res.string.session_save_in_month, "October 2026")
        val over = categorySaveFeedback("Groceries", 2, -30_000, true, false, october, ::format)
        assertEquals(pluralUiText(Res.plurals.session_save_across_categories, 3, 3), over.title)
        assertEquals(uiText(Res.string.session_save_over_by, named("Groceries"), "₹300", october), over.text)
        assertTrue(over.over)
        assertEquals(uiText(Res.string.session_save_includes_waiting), over.detail)
    }

    @Test
    fun theAccountsBalanceFollowsUnlessAmountsAreHidden() {
        val thisMonth = uiText(Res.string.session_save_this_month)
        val shown = categorySaveFeedback("Groceries", 0, 124_000, true, false, thisMonth, ::format, "Checking" to 98_765)
        assertEquals(
            uiText(
                Res.string.session_dot_pair,
                uiText(Res.string.session_dot_pair, "Checking", "₹987"),
                uiText(Res.string.session_save_includes_waiting),
            ),
            shown.detail,
        )
        assertNull(categorySaveFeedback("Groceries", 0, 124_000, false, true, thisMonth, ::format, "Checking" to 98_765).detail)
        assertTrue(AppState().balanceAfterSaveEnabled)
    }

    @Test
    fun hideAmountsLeavesTheAmountOut() {
        val thisMonth = uiText(Res.string.session_save_this_month)
        assertEquals(
            uiText(Res.string.session_save_within_budget, named("Groceries"), thisMonth),
            categorySaveFeedback("Groceries", 0, 124_000, false, true, thisMonth, ::format).text,
        )
        assertEquals(
            uiText(Res.string.session_save_over_budget, named("Groceries"), thisMonth),
            categorySaveFeedback("Groceries", 0, -1, false, true, thisMonth, ::format).text,
        )
    }
}
