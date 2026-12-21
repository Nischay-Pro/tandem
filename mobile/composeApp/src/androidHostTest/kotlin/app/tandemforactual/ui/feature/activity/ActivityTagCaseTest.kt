package app.tandemforactual.ui.feature.activity

import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.search.ActivitySearchRecord
import app.tandemforactual.ui.core.search.matchesActivitySearch
import app.tandemforactual.ui.feature.activity.components.activityQuickFilters
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Tags match case by case everywhere in Activity, as Actual's tag filter does. */
class ActivityTagCaseTest {
    private fun record(notes: String) = ActivitySearchRecord("Shop", null, "Bank", "bank", "Food", "food", notes, "2026-11-02", -1_000)

    private val upper = record("Lunch #Food")
    private val lower = record("Lunch #food")

    private fun tagFilter(value: String) = ActivitySearchFilter(ActivitySearchField.TAG, value, "#$value".asUiText())

    @Test
    fun theTagFilterAndTagQueriesMatchTheSameCapitalsOnly() {
        assertTrue(matchesActivitySearch(upper, "", listOf(tagFilter("Food"))))
        assertFalse(matchesActivitySearch(lower, "", listOf(tagFilter("Food"))))
        assertTrue(matchesActivitySearch(lower, "TAG:food", emptyList()))
        assertFalse(matchesActivitySearch(upper, "tag:food", emptyList()))
        assertFalse(matchesActivitySearch(lower, "tag:#Food", emptyList()))
    }

    @Test
    fun tagsThatDifferOnlyInCapitalsAreSeparateSuggestionsAndQuickFilters() {
        val records = listOf(upper, lower)
        assertEquals(listOf("Food", "food"), activitySearchSuggestions("#fo", records).map { it.value })
        assertEquals(listOf("Food", "food"), activitySearchSuggestions("tag:f", records).map { it.value })
        assertEquals(
            listOf("Food", "food"),
            activityQuickFilters(records).filter { it.field == ActivitySearchField.TAG }.map { it.value },
        )
    }

    @Test
    fun aCapitalInTheQueryMakesTagSuggestionsMatchCaseAsActualsSmartCase() {
        val records = listOf(upper, lower)
        assertEquals(listOf("Food"), activitySearchSuggestions("tag:F", records).map { it.value })
        assertEquals(listOf("fOod"), activitySearchSuggestions("#fO", listOf(record("#fOod"), lower)).map { it.value })
        val tagMatches = { query: String ->
            activitySearchSuggestions(query, records).filter { it.field == ActivitySearchField.TAG }.map { it.value }
        }
        assertEquals(listOf("Food", "food"), tagMatches("oo"))
        assertEquals(listOf("Food"), tagMatches("Fo"))
    }

    @Test
    fun tagsEndOnlyAtJavaScriptWhitespace() {
        assertTrue(matchesActivitySearch(record("#trip\uFEFFlunch"), "tag:trip", emptyList()))
        assertFalse(matchesActivitySearch(record("#trip\u0085x"), "tag:trip", emptyList()))
        assertTrue(matchesActivitySearch(record("#trip.day"), "tag:trip.day", emptyList()))
        assertTrue(matchesActivitySearch(record("#a#b"), "tag:b", emptyList()))
        assertFalse(matchesActivitySearch(record("##trip"), "tag:trip", emptyList()))
    }
}
