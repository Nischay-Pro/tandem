package app.tandemforactual.ui

import app.tandemforactual.data.planning.SavedSearch
import app.tandemforactual.data.planning.SavedSearchFilter
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.feature.activity.SavedActivitySearch
import app.tandemforactual.ui.feature.activity.activityFilters
import app.tandemforactual.ui.feature.activity.summary
import app.tandemforactual.ui.feature.activity.toSavedSearch
import app.tandemforactual.ui.feature.reports.summary
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_saved_search_filters
import app.tandemforactual.ui.generated.resources.activity_search_all_transactions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

class SavedSearchPresentationTest {
    @Test
    fun savedSearchesKeepTheirFiltersAndDescribeThemselves() =
        runBlocking {
            savedSearchesRoundTrip()
        }

    private suspend fun savedSearchesRoundTrip() {
        val draft =
            SavedActivitySearch(
                "budget",
                "Coffee",
                "cafe",
                listOf(ActivitySearchFilter(ActivitySearchField.TAG, "treat", "#treat".asUiText())),
            )
        val saved = draft.toSavedSearch("s1")
        assertEquals(SavedSearch("s1", "Coffee", "cafe", listOf(SavedSearchFilter("TAG", "treat", "#treat"))), saved)
        assertEquals(draft.filters, saved.activityFilters())
        assertEquals(emptyList(), saved.copy(filters = listOf(SavedSearchFilter("GONE", "", ""))).activityFilters())
        assertEquals(listOf("“cafe”".asUiText(), pluralUiText(Res.plurals.activity_saved_search_filters, 1, 1)), saved.summary())
        assertEquals(listOf(uiText(Res.string.activity_search_all_transactions)), SavedSearch("s2", "Empty").summary())
        assertEquals(emptyList(), SavedSearch("s4", "Coffee", " coffee ").summary())
        assertEquals(
            listOf(pluralUiText(Res.plurals.activity_saved_search_filters, 3, 3)),
            SavedSearch("s3", "x", " ", List(3) { SavedSearchFilter("TAG", "$it", "$it") }).summary(),
        )
    }

    @Test
    fun aSavedFilterThatNamesARecordComesBackAsAHideableName() {
        val saved =
            SavedSearch(
                "s5",
                "Food",
                "",
                listOf(SavedSearchFilter("CATEGORY", "c1", "Category is: Groceries"), SavedSearchFilter("TAG", "x", "#x")),
            )

        assertEquals(
            listOf(named("Category is: Groceries"), "#x".asUiText()),
            saved.activityFilters().map { it.label },
        )
    }
}
