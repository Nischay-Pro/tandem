@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.SavedSearch
import app.tandemforactual.ui.core.MAX_SAVED_SEARCH_NAME_LENGTH
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.savePlanningWithUndo
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.activity.ActivitySearchFilterChip
import app.tandemforactual.ui.feature.activity.ActivitySearchQuickFilter
import app.tandemforactual.ui.feature.activity.ActivitySearchSuggestion
import app.tandemforactual.ui.feature.activity.ActivitySortControl
import app.tandemforactual.ui.feature.activity.activityFilters
import app.tandemforactual.ui.feature.activity.isActivitySearchFilterActive
import app.tandemforactual.ui.feature.activity.summary
import app.tandemforactual.ui.feature.activity.toggleActivitySearchFilter
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_save_search
import app.tandemforactual.ui.generated.resources.activity_search_all_transactions
import app.tandemforactual.ui.generated.resources.activity_search_delete_saved
import app.tandemforactual.ui.generated.resources.activity_search_quick_filters
import app.tandemforactual.ui.generated.resources.activity_search_results
import app.tandemforactual.ui.generated.resources.activity_search_saved_deleted
import app.tandemforactual.ui.generated.resources.home_layout_more_title
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.X
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** The saved searches row, and a "Save search" button while a query or filter is active. */
@Composable
internal fun ActivitySavedSearchControls(
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
    search: String,
    saveSearch: SaveActivitySearchState,
    onSearchChange: (String) -> Unit,
) {
    val savedSearches = mobileSession.planning.savedSearches
    val filters = state.activitySearchFilters
    val filterLabels = filters.map { it.label.resolve() }
    if (savedSearches.isNotEmpty()) {
        ActivitySavedSearchesRow(
            savedSearches,
            onApply = { savedSearch ->
                onSearchChange(savedSearch.query)
                state.activitySearchFilters = savedSearch.activityFilters()
            },
            onRemove = { savedSearch ->
                scope.launch {
                    val message = getString(Res.string.activity_search_saved_deleted, savedSearch.name)
                    mobileSession.deleteSavedSearchWithUndo(state.selectedBudgetId, savedSearch, message)
                }
            },
        )
    }
    if (search.isNotBlank() || filters.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ActivitySearchFilterChips(filters, Modifier.weight(1f)) { state.activitySearchFilters = filters - it }
            ActivitySaveSearchButton {
                saveSearch.savedSearchNameDraft =
                    search.trim().ifBlank {
                        filterLabels.joinToString(" · ").take(MAX_SAVED_SEARCH_NAME_LENGTH)
                    }
                saveSearch.showSaveSearchDialog = true
            }
        }
    }
}

/** Deletes [search] and offers to bring it back; false when the budget can't be changed. */
internal suspend fun TandemMobileSession.deleteSavedSearchWithUndo(
    budgetId: String,
    search: SavedSearch,
    message: String,
): Boolean = savePlanningWithUndo(budgetId, message.asUiText()) { planning.deleteSavedSearch(budgetId, search.id) }

/** Saved searches as a scrolling row of cards; tapping one applies it. */
@Composable
private fun ActivitySavedSearchesRow(
    savedSearches: List<SavedSearch>,
    onApply: (SavedSearch) -> Unit,
    onRemove: (SavedSearch) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        savedSearches.forEach { savedSearch ->
            SurfaceCard(onClick = { onApply(savedSearch) }) {
                Row(
                    Modifier.widthIn(min = 132.dp, max = 220.dp).padding(start = TandemSpacing.medium),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                ) {
                    Column(Modifier.weight(1f).padding(vertical = TandemSpacing.small)) {
                        Text(
                            savedSearch.name,
                            color = tandemPalette.text,
                            fontSize = TandemTypography.caption,
                        )
                        val summary = savedSearch.summary()
                        if (summary.isNotEmpty()) {
                            Text(
                                summary.map { it.resolve() }.joinToString(" · "),
                                color = tandemPalette.muted,
                                fontSize = TandemTypography.caption,
                            )
                        }
                    }
                    TandemIconButton(
                        Lucide.X,
                        stringResource(Res.string.activity_search_delete_saved, savedSearch.name),
                        sizeDp = 36,
                        iconSizeDp = 16,
                    ) {
                        onRemove(savedSearch)
                    }
                }
            }
        }
    }
}

/** The "Save search" button shown while a query or filter is active, at the end of the active filters. */
@Composable
private fun ActivitySaveSearchButton(onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Icon(Lucide.Plus, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = tandemPalette.accent)
        Spacer(Modifier.width(TandemSpacing.extraSmall))
        Text(stringResource(Res.string.activity_save_search), color = tandemPalette.accent, fontSize = TandemTypography.caption)
    }
}

/** The active filters as removable chips, wrapping onto more rows so every one shows whole. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActivitySearchFilterChips(
    filters: List<ActivitySearchFilter>,
    modifier: Modifier = Modifier,
    onRemove: (ActivitySearchFilter) -> Unit,
) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        filters.forEach { filter ->
            ActivitySearchFilterChip(filter) { onRemove(filter) }
        }
    }
}

/** Quick filters before anything is typed, or suggestions that match the query. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActivitySearchSuggestions(
    state: AppState,
    search: String,
    quickFilters: List<ActivitySearchFilter>,
    suggestions: List<ActivitySearchFilter>,
    onSuggestionApplied: () -> Unit,
) {
    val shownSuggestions =
        if (search.isBlank()) {
            quickFilters.filterNot { isActivitySearchFilterActive(state.activitySearchFilters, it) }
        } else {
            suggestions.filterNot { it.label.resolve().equals(search.trim(), ignoreCase = true) }
        }
    if (shownSuggestions.isEmpty()) return
    Text(
        stringResource(if (search.isBlank()) Res.string.activity_search_quick_filters else Res.string.home_layout_more_title),
        color = tandemPalette.muted,
        fontSize = TandemTypography.caption,
        fontWeight = FontWeight.SemiBold,
    )
    if (search.isBlank()) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            shownSuggestions.take(MAX_SHOWN_SUGGESTIONS).forEach { suggestion ->
                ActivitySearchQuickFilter(suggestion, isActive = false) {
                    state.activitySearchFilters =
                        toggleActivitySearchFilter(state.activitySearchFilters, suggestion)
                }
            }
        }
    } else {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
        ) {
            shownSuggestions.take(MAX_SHOWN_SUGGESTIONS).forEach { suggestion ->
                ActivitySearchSuggestion(suggestion) {
                    state.activitySearchFilters =
                        toggleActivitySearchFilter(state.activitySearchFilters, suggestion)
                    onSuggestionApplied()
                }
            }
        }
    }
}

/** The results title and count with the sort control, stacked at large font scales. */
@Composable
internal fun ActivitySearchResultsHeader(
    state: AppState,
    hasActiveSearch: Boolean,
    resultCount: Int,
) {
    if (LocalDensity.current.fontScale >= STACKED_RESULTS_HEADER_FONT_SCALE) {
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ActivitySearchResultsTitle(hasActiveSearch, resultCount)
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                ActivitySortControl(state.activitySortOrder) { state.activitySortOrder = it }
            }
        }
    } else {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ActivitySearchResultsTitle(hasActiveSearch, resultCount)
            }
            ActivitySortControl(state.activitySortOrder) { state.activitySortOrder = it }
        }
    }
}

@Composable
private fun ActivitySearchResultsTitle(
    hasActiveSearch: Boolean,
    resultCount: Int,
) {
    Text(
        stringResource(if (hasActiveSearch) Res.string.activity_search_results else Res.string.activity_search_all_transactions),
        color = tandemPalette.text,
        fontSize = TandemTypography.cardTitle,
        fontWeight = FontWeight.SemiBold,
    )
    Text(
        formatInteger(resultCount),
        color = tandemPalette.muted,
        fontSize = TandemTypography.caption,
    )
}

private const val MAX_SHOWN_SUGGESTIONS = 8

private const val STACKED_RESULTS_HEADER_FONT_SCALE = 1.3f
