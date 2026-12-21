package app.tandemforactual.ui.feature.activity

import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.search.ActivitySearchRecord
import app.tandemforactual.ui.core.search.matchesActivitySearch
import app.tandemforactual.ui.core.search.parseActivitySearchTags
import kotlin.test.Test
import kotlin.test.assertEquals

/** The filters a report's drill-down adds: Actual's "is not one of", exact tag sets and the signs it keeps. */
class ActivitySearchExclusionTest {
    private fun record(
        categoryId: String?,
        accountId: String?,
        amount: Long = -1_000,
        notes: String = "",
    ) = ActivitySearchRecord("Shop", null, "Bank", accountId, "Food", categoryId, notes, "2026-11-02", amount)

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
    fun aTagSetKeepsRowsUsingExactlyItsTagsOfTheReportsOnes() {
        fun tagged(
            notes: String,
            value: String,
        ) = matches(record("food", "bank", notes = notes), ActivitySearchField.TAG_SET, value)
        val notes = listOf("#trip lunch #extra", "#trip #Weekly", "#Trip", "##trip", "", "#trip.day")
        assertEquals(listOf(true, false, false, false, false, false), notes.map { tagged(it, "trip#Weekly food") })
        assertEquals(listOf(false, false, true, true, true, true), notes.map { tagged(it, "#trip Weekly food") })
        assertEquals(listOf(true, true, false, false, false, false), notes.map { tagged(it, "trip") })
    }

    @Test
    fun tagsEndWhereJavaScriptWhitespaceDoesAsInActualAndTheDonut() {
        assertEquals(listOf("trip"), parseActivitySearchTags("#trip\uFEFFlunch"))
        assertEquals(listOf("trip\u0085x"), parseActivitySearchTags("#trip\u0085x"))
        assertEquals(true, matches(record("food", "bank", notes = "#trip\uFEFF#Weekly"), ActivitySearchField.TAG_SET, "trip Weekly#"))
        assertEquals(false, matches(record("food", "bank", notes = "#trip\u0085x"), ActivitySearchField.TAG_SET, "trip#"))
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
