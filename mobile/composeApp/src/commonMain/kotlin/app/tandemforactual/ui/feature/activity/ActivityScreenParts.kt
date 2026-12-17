@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.DropdownMenu
import androidx.compose.material.DropdownMenuItem
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import app.tandemforactual.ui.core.search.ActivitySortOrder
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_sort_label
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

internal fun shouldShowActivityDateHeader(
    currentDateLabel: String,
    previousDateLabel: String?,
    groupsByDate: Boolean = true,
): Boolean = groupsByDate && previousDateLabel != currentDateLabel

internal fun activityRowKey(
    index: Int,
    transaction: TransactionItem,
): String = "activity:${transaction.recordId ?: "$index:${transaction.dateLabel}:${transaction.payee}:${transaction.amountMinorUnits}"}"

@Composable
internal fun ActivitySortControl(
    selected: ActivitySortOrder,
    onSelect: (ActivitySortOrder) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }, modifier = Modifier.heightIn(min = MIN_TOUCH_TARGET)) {
            Text(
                stringResource(Res.string.activity_sort_label, stringResource(selected.label)),
                color = tandemPalette.text,
                fontSize = TandemTypography.caption,
            )
            Icon(
                Lucide.ChevronDown,
                contentDescription = null,
                modifier = Modifier.padding(start = TandemSpacing.xxSmall).size(TandemIconSize.small),
                tint = tandemPalette.muted,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ActivitySortOrder.entries.forEach { option ->
                DropdownMenuItem(
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                ) {
                    Text(stringResource(option.label), color = tandemPalette.text, fontSize = TandemTypography.compactBody)
                }
            }
        }
    }
}

/**
 * Moves the list to its top when its rows switch to another sort order. A lazy list keeps its place by row, so it would
 * otherwise stay on the row it showed, which a new order can put near the end.
 */
@Composable
internal fun ScrollToTopOnSortChangeEffect(
    shownOrder: ActivitySortOrder,
    listState: LazyListState,
) {
    var lastShownOrder by rememberSaveable { mutableStateOf(shownOrder.name) }
    SideEffect {
        if (lastShownOrder != shownOrder.name) {
            lastShownOrder = shownOrder.name
            listState.requestScrollToItem(0)
        }
    }
}
