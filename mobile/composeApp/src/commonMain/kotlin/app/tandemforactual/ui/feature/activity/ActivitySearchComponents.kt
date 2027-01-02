@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.activity.components.ActivitySelectionState
import app.tandemforactual.ui.feature.activity.components.SaveActivitySearchSheet
import app.tandemforactual.ui.feature.activity.components.SaveActivitySearchState
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_search_remove_filter
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleDot
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Receipt
import com.composables.icons.lucide.ReceiptText
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Tags
import com.composables.icons.lucide.X
import com.composables.icons.lucide.Zap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ActivitySearchFilterChip(
    filter: ActivitySearchFilter,
    onRemove: () -> Unit,
) {
    val palette = tandemPalette
    val label = filter.label.resolve()
    Row(
        Modifier
            .clip(RoundedCornerShape(TandemShapes.pill))
            .background(palette.accentSurface)
            .heightIn(min = MIN_TOUCH_TARGET)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(Res.string.activity_search_remove_filter, label),
                onClick = onRemove,
            ).padding(
                start = TandemSpacing.medium,
                end = TandemSpacing.small,
                top = TandemSpacing.small,
                bottom = TandemSpacing.small,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        Text(
            label,
            Modifier.weight(1f, fill = false),
            color = palette.accent,
            fontSize = TandemTypography.caption,
        )
        Icon(
            Lucide.X,
            contentDescription = null,
            modifier = Modifier.size(TandemIconSize.small),
            tint = palette.accent,
        )
    }
}

@Composable
internal fun ActivitySearchSuggestion(
    suggestion: ActivitySearchFilter,
    onClick: () -> Unit,
) {
    val label = suggestion.label.resolve()
    SurfaceCard(onClick = onClick) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = MIN_TOUCH_TARGET)
                .padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.small),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            Icon(
                when (suggestion.field) {
                    ActivitySearchField.DATE_MONTH,
                    ActivitySearchField.DATE_ON,
                    ActivitySearchField.DATE_RANGE,
                    ActivitySearchField.DATE_MONTH_OF_YEAR,
                    ActivitySearchField.DATE_MONTH_DAY,
                    -> Lucide.CalendarDays

                    ActivitySearchField.ACCOUNT, ActivitySearchField.ACCOUNT_IN, ActivitySearchField.ACCOUNT_NOT_IN -> ConceptIcons.account

                    ActivitySearchField.CATEGORY,
                    ActivitySearchField.CATEGORY_GROUP,
                    ActivitySearchField.CATEGORY_IN,
                    ActivitySearchField.CATEGORY_GROUP_IN,
                    ActivitySearchField.CATEGORY_NOT_IN,
                    ActivitySearchField.TAG,
                    ActivitySearchField.TAG_SET,
                    -> Lucide.Tags

                    ActivitySearchField.TRANSFER -> Lucide.Zap

                    ActivitySearchField.RECORD_IN -> Lucide.ReceiptText

                    ActivitySearchField.HAS_RECEIPT, ActivitySearchField.NO_RECEIPT -> Lucide.ReceiptText

                    ActivitySearchField.CLEARED,
                    ActivitySearchField.RECONCILED,
                    ActivitySearchField.APPROVED,
                    ActivitySearchField.MATCHED,
                    -> Lucide.Check

                    ActivitySearchField.UNCLEARED,
                    ActivitySearchField.UNRECONCILED,
                    ActivitySearchField.UNAPPROVED,
                    ActivitySearchField.UNMATCHED,
                    -> Lucide.CircleDot

                    ActivitySearchField.OUTFLOW_IS, ActivitySearchField.OUTFLOW_AT_LEAST, ActivitySearchField.OUTFLOW_AT_MOST,
                    ActivitySearchField.INFLOW_IS, ActivitySearchField.INFLOW_AT_LEAST, ActivitySearchField.INFLOW_AT_MOST,
                    ActivitySearchField.INCOME, ActivitySearchField.SPENDING,
                    -> Lucide.Receipt

                    else -> Lucide.Search
                },
                contentDescription = null,
                modifier = Modifier.size(TandemIconSize.medium),
                tint = tandemPalette.accent,
            )
            Text(
                label,
                color = tandemPalette.text,
                fontSize = TandemTypography.compactBody,
            )
        }
    }
}

@Composable
internal fun ActivitySearchQuickFilter(
    filter: ActivitySearchFilter,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    val label = filter.label.resolve()
    Row(
        Modifier
            .heightIn(min = MIN_TOUCH_TARGET)
            .clip(RoundedCornerShape(TandemShapes.pill))
            .background(palette.raised)
            .toggleable(value = isActive, role = Role.Checkbox, onValueChange = { onClick() })
            .padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        Icon(
            if (isActive) Lucide.Minus else Lucide.Plus,
            contentDescription = null,
            modifier = Modifier.size(TandemIconSize.small),
            tint = palette.accent,
        )
        Text(label, color = palette.text, fontSize = TandemTypography.caption)
    }
}

/** Clears the selection and returns to the top when the query or filters change, so new suggestions are in view. */
@Composable
internal fun SearchQueryChangedEffect(
    search: String,
    filters: List<ActivitySearchFilter>,
    selection: ActivitySelectionState,
    resultsListState: LazyListState,
) {
    var shownQuery by remember { mutableStateOf(search to filters) }
    LaunchedEffect(search, filters) {
        selection.clear()
        if (shownQuery != (search to filters)) {
            shownQuery = search to filters
            resultsListState.scrollToItem(0)
        }
    }
}

@Composable
internal fun ActivitySaveSearchSheet(
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
    saveSearch: SaveActivitySearchState,
    search: String,
    filters: List<ActivitySearchFilter>,
) {
    val savedSearches = mobileSession.planning.savedSearches
    SaveActivitySearchSheet(saveSearch) { name ->
        val id = savedSearches.firstOrNull { it.name.equals(name, ignoreCase = true) }?.id ?: newSavedSearchId()
        val entry = SavedActivitySearch(state.selectedBudgetId, name, search, filters)
        scope.launch {
            mobileSession.finishing(state.selectedBudgetId) { budget -> mobileSession.planning.saveSearch(budget, entry.toSavedSearch(id)) }
        }
    }
}
