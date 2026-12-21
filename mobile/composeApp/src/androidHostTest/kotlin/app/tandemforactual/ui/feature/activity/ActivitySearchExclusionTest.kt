package app.tandemforactual.ui.feature.activity

import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.search.ActivitySearchRecord
import app.tandemforactual.ui.core.search.matchesActivitySearch
import kotlin.test.Test
import kotlin.test.assertEquals

/** The filters that leave records out, as Actual's "is not one of", and the signs a report's drill-down keeps. */
class ActivitySearchExclusionTest {
    private fun record(
        categoryId: String?,
        accountId: String?,
        amount: Long = -1_000,
    ) = ActivitySearchRecord("Shop", null, "Bank", accountId, "Food", categoryId, "", "2026-11-02", amount)

    private fun matches(
        record: ActivitySearchRecord,
        field: ActivitySearchField,
        value: String,
    ) = matchesActivitySearch(record, "", listOf(ActivitySearchFilter(field, value, "".asUiText())))

    @Test
    fun categoryIsNotOneOfKeepsUncategorizedRows() {
        val field = ActivitySearchField.CATEGORY_NOT_IN
        assertEquals(
            listOf(false, false, true, true),
            listOf("gifts", "old", "food", null).map { matches(record(it, "bank"), field, "gifts,old") },
        )
    }

    @Test
    fun accountIsNotOneOfKeepsRowsWithoutAnAccount() {
        val field = ActivitySearchField.ACCOUNT_NOT_IN
        assertEquals(
            listOf(false, true, true),
            listOf("brokerage", "bank", null).map { matches(record("food", it), field, "brokerage") },
        )
    }

    @Test
    fun atLeastZeroKeepsOnlyMoneyMovingThatWay() {
        val amounts = listOf(-1_000L, 0L, 1_000L)
        assertEquals(
            listOf(true, false, false),
            amounts.map { matches(record("food", "bank", it), ActivitySearchField.OUTFLOW_AT_LEAST, "0") },
        )
        assertEquals(
            listOf(false, false, true),
            amounts.map { matches(record("food", "bank", it), ActivitySearchField.INFLOW_AT_LEAST, "0") },
        )
    }
}
