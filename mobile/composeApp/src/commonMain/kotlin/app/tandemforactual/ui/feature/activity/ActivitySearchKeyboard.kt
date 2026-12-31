@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import app.tandemforactual.data.store.ActivitySearchLabels
import app.tandemforactual.data.store.ActivitySearchSpec
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.activity.ActivitySearchWindow
import app.tandemforactual.ui.design.theme.keyboardInsetPx

/** With the keyboard up the list is short, so the first matching row is brought into view instead of the suggestions above it. */
@Composable
internal fun ShowFirstResultWithKeyboard(
    listState: LazyListState,
    rows: Int,
) {
    val keyboardOpen = keyboardInsetPx() > 0
    LaunchedEffect(keyboardOpen, rows > 0) {
        if (!keyboardOpen || rows == 0) return@LaunchedEffect
        withFrameNanos { }
        val first = firstResultItemIndex(listState.layoutInfo.totalItemsCount, rows)
        if (listState.firstVisibleItemIndex < first) listState.scrollToItem(first)
    }
}

/** The list index of the first matching row, when the rows are the last [rows] items. */
internal fun firstResultItemIndex(
    itemCount: Int,
    rows: Int,
): Int = (itemCount - rows).coerceAtLeast(0)

/**
 * How a compact search says that it runs: with rows already on screen they matter more than a line saying so, which is
 * [quiet] then, and the field shows it while [busy].
 */
internal class CompactSearchSigns(
    val quiet: Boolean,
    val busy: Boolean,
)

/** The signs for a compact search, bringing its first match under the field on the way. */
@Composable
internal fun compactSearchSigns(
    compact: Boolean,
    windowed: Boolean,
    listState: LazyListState,
    mobileSession: TandemMobileSession,
    query: Any,
): CompactSearchSigns {
    val window = mobileSession.activity.searchWindow
    ShowFirstMatchWhileCompact(compact && windowed, listState, window, query)
    val quiet = compact && window.items.isNotEmpty()
    val runs = window.isSearching || mobileSession.activity.searchPreparation.isPreparing
    return CompactSearchSigns(quiet, quiet && runs)
}

/**
 * While [compact], brings the first match under the field once for each [query] and once for each search that answers, so a
 * change to the budget leaves the list where the user scrolled it. The index is fixed, the one after the header, because the
 * list may not have been measured with the new rows yet.
 */
@Composable
private fun ShowFirstMatchWhileCompact(
    compact: Boolean,
    listState: LazyListState,
    window: ActivitySearchWindow,
    query: Any,
) {
    if (!compact) return
    var shown by remember { mutableStateOf<Any?>(null) }
    val searched = query to window.answered?.withoutNames()
    val matches = window.items
    LaunchedEffect(searched, matches) {
        val first = matches.firstOrNull() ?: return@LaunchedEffect
        // The rows of a new answer are built after it arrives.
        if (shown == searched || first.recordId != window.rows.firstOrNull()?.recordId) return@LaunchedEffect
        withFrameNanos { }
        // After an earlier scroll the list follows the old first match by its key, past newer ones.
        val followsKey = shown != null
        // Set before scrolling, which a dragging finger cancels.
        shown = searched
        if (followsKey || listState.firstVisibleItemIndex < FIRST_MATCH_ITEM) listState.scrollToItem(FIRST_MATCH_ITEM)
    }
}

/** What was searched for, without what the budget's names put into it: a sync changes those while the search stays. */
private fun ActivitySearchSpec.withoutNames(): ActivitySearchSpec =
    copy(
        text = text?.copy(payeeIds = emptySet(), accountIds = emptySet(), categoryIds = emptySet()),
        clauses = emptyList(),
        labels = ActivitySearchLabels(),
        counted = null,
    )

/** The search header is the only list item above the matches. */
private const val FIRST_MATCH_ITEM = 1
