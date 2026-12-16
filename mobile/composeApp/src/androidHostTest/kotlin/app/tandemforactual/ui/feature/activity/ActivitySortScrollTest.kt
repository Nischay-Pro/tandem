package app.tandemforactual.ui.feature.activity

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.search.ActivitySearchRecord
import app.tandemforactual.ui.core.search.ActivitySortOrder
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.feature.activity.components.ActivitySearchMatches
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class ActivitySortScrollTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val newestFirst =
        (0 until ROWS).map { day ->
            val date = "2026-12-${(ROWS - day).toString().padStart(2, '0')}"
            val payee = "Payee ${'A' + day % LETTERS}"
            ActivitySearchRecord(payee, null, "Cash wallet", "cash", "", null, "", date, -(day + 1) * CENTS, recordId = "t$day")
        }
    private val newestMatches = ActivitySearchMatches(newestFirst, newestFirst.indices.toList())

    @Test
    fun everySortOrderStartsAtItsFirstRowAfterScrollingTheNewestFirstList() {
        val shown = showResults(newestMatches)
        ActivitySortOrder.entries.filter { it != ActivitySortOrder.NEWEST_FIRST }.forEach { order ->
            val sorted = ActivitySearchMatches(newestFirst, sortActivitySearchIndices(newestMatches.indices, newestFirst, order), order)
            composeTestRule.runOnIdle { shown.matches = newestMatches }
            shown.scrollTo(FIRST_SCROLLED_ROW)

            composeTestRule.runOnIdle { shown.matches = sorted }
            composeTestRule.waitForIdle()

            assertEquals(0, shown.listState.firstVisibleItemIndex, "$order")
            assertEquals(sorted.indices.first(), shown.firstVisibleRecordIndex(), "$order")
        }
    }

    @Test
    fun newRowsInTheSameOrderKeepThePlace() {
        val oldestIndices = sortActivitySearchIndices(newestMatches.indices, newestFirst, ActivitySortOrder.OLDEST_FIRST)
        val oldest = ActivitySearchMatches(newestFirst, oldestIndices, ActivitySortOrder.OLDEST_FIRST)
        val shown = showResults(oldest)

        shown.scrollTo(FIRST_SCROLLED_ROW)
        val anchored = shown.firstVisibleRecordIndex()
        composeTestRule.runOnIdle {
            shown.matches =
                ActivitySearchMatches(newestFirst, oldest.indices.drop(1), ActivitySortOrder.OLDEST_FIRST)
        }
        composeTestRule.waitForIdle()

        assertEquals(anchored, shown.firstVisibleRecordIndex())
    }

    @Test
    fun activityRowsAreReadyWithoutASortOnlyForNewestFirstOrACachedSort() {
        val items =
            newestFirst.map {
                TransactionItem(
                    it.payee,
                    "",
                    it.dateIso,
                    it.amountMinorUnits,
                    "",
                    recordId = it.recordId,
                    dateIso = it.dateIso,
                )
            }
        val cached = items.asReversed()

        val newest = readySortedActivityRows(items, null, ActivitySortOrder.NEWEST_FIRST)
        assertSame(items, newest?.rows)
        assertEquals(ActivitySortOrder.NEWEST_FIRST, newest?.order)
        val oldest = readySortedActivityRows(items, cached, ActivitySortOrder.OLDEST_FIRST)
        assertSame(cached, oldest?.rows)
        assertEquals(ActivitySortOrder.OLDEST_FIRST, oldest?.order)
        assertNull(readySortedActivityRows(items, null, ActivitySortOrder.PAYEE_A_TO_Z))
    }

    private fun showResults(initial: ActivitySearchMatches): ShownResults {
        val shown = ShownResults(initial)
        composeTestRule.setContent {
            val listState = rememberLazyListState()
            shown.listState = listState
            ScrollToTopOnSortChangeEffect(shown.matches.order, listState)
            LazyColumn(state = listState, modifier = Modifier.height(400.dp)) {
                item(key = "search-header") { Text("Results ${shown.matches.indices.size}", Modifier.fillMaxWidth().height(ROW_HEIGHT.dp)) }
                items(shown.matches.indices, key = { "search:${newestFirst[it].recordId}" }) { index ->
                    Text(newestFirst[index].dateIso, Modifier.fillMaxWidth().height(ROW_HEIGHT.dp))
                }
            }
        }
        return shown
    }

    private fun ShownResults.scrollTo(row: Int) {
        composeTestRule.runOnIdle { listState.requestScrollToItem(row) }
        composeTestRule.waitForIdle()
        assertEquals(row, listState.firstVisibleItemIndex)
    }

    private class ShownResults(
        initial: ActivitySearchMatches,
    ) {
        var matches by mutableStateOf(initial)
        lateinit var listState: LazyListState

        fun firstVisibleRecordIndex(): Int? =
            listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index > 0 }
                ?.let { matches.indices[it.index - 1] }
    }

    private companion object {
        const val ROWS = 28
        const val LETTERS = 26
        const val CENTS = 100L
        const val ROW_HEIGHT = 56
        const val FIRST_SCROLLED_ROW = 2
    }
}
