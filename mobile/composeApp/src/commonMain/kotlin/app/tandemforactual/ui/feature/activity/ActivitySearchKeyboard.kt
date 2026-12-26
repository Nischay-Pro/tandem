@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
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
