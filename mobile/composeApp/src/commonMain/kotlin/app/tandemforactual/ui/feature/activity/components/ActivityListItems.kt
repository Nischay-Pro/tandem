@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.search.ActivitySortOrder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_choose_a_budget
import app.tandemforactual.ui.generated.resources.activity_choose_budget
import app.tandemforactual.ui.generated.resources.activity_empty_message
import app.tandemforactual.ui.generated.resources.activity_empty_title
import app.tandemforactual.ui.generated.resources.activity_open_budget
import app.tandemforactual.ui.generated.resources.activity_search_transactions
import app.tandemforactual.ui.generated.resources.error_state_retry
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Search
import kotlinx.coroutines.flow.collect
import org.jetbrains.compose.resources.stringResource

/** Loads the first activity page, more pages near the end of the list, and every page for a non-default sort. */
@Composable
internal fun ActivityPagingEffects(
    mobileSession: TandemMobileSession,
    budgetId: String,
    isLiveBudget: Boolean,
    activityListState: LazyListState,
    sortOrder: ActivitySortOrder,
) {
    LaunchedEffect(isLiveBudget, budgetId) {
        if (isLiveBudget) mobileSession.activity.ensureActivityTransactionsLoaded(budgetId)
    }
    LaunchedEffect(
        activityListState,
        isLiveBudget,
        budgetId,
    ) {
        if (!isLiveBudget) return@LaunchedEffect
        snapshotFlow {
            val layout = activityListState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            val nearEnd = lastVisible >= layout.totalItemsCount - 8 && layout.totalItemsCount > 0
            nearEnd && mobileSession.activity.hasMoreActivityTransactions && !mobileSession.activity.isLoadingActivityTransactions
        }.collect { shouldLoadMore ->
            if (shouldLoadMore) {
                mobileSession.activity.loadMoreActivityTransactions(budgetId)
            }
        }
    }
    LaunchedEffect(isLiveBudget, budgetId, sortOrder) {
        if (isLiveBudget && sortOrder != ActivitySortOrder.NEWEST_FIRST) {
            mobileSession.activity.ensureActivityTransactionsLoaded(budgetId)
            while (mobileSession.activity.hasMoreActivityTransactions && mobileSession.activity.activityTransactionPageError == null) {
                mobileSession.activity.loadMoreActivityTransactions(budgetId)
            }
        }
    }
}

/** The card that opens transaction search. */
internal fun LazyListScope.activitySearchEntryItem(onClick: () -> Unit) {
    item(key = "activity-search-entry") {
        SurfaceCard(
            Modifier.padding(bottom = TandemSpacing.small),
            onClick = onClick,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(TandemSpacing.medium),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
            ) {
                Icon(Lucide.Search, contentDescription = null, modifier = Modifier.size(TandemIconSize.large), tint = tandemPalette.accent)
                Text(
                    stringResource(Res.string.activity_search_transactions),
                    color = tandemPalette.muted,
                    fontSize = TandemTypography.compactBody,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    Lucide.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(TandemIconSize.medium),
                    tint = tandemPalette.muted,
                )
            }
        }
    }
}

/** Shown when there are no transactions, or no budget is open yet. */
internal fun LazyListScope.activityEmptyItem(
    isLiveBudget: Boolean,
    navigation: AppNavigation,
) {
    item(key = "activity-empty") {
        EmptyStateCard(
            stringResource(if (isLiveBudget) Res.string.activity_empty_title else Res.string.activity_choose_a_budget),
            stringResource(if (isLiveBudget) Res.string.activity_empty_message else Res.string.activity_open_budget),
            actionLabel = stringResource(Res.string.activity_choose_budget).takeIf { !isLiveBudget },
            onAction = { navigation.open(AppRoute.BUDGET_CHOOSER) }.takeIf { !isLiveBudget },
        )
    }
}

/** A spinner while the next page loads, or a retry button when it failed; empty otherwise. */
internal fun LazyListScope.activityPageStatusItem(
    mobileSession: TandemMobileSession,
    onRetry: () -> Unit,
) {
    item(key = "activity-page-status", contentType = "activity-page-status") {
        if (mobileSession.activity.activityTransactionPageError != null) {
            TandemActionButton(
                stringResource(Res.string.error_state_retry),
                TandemActionButtonTone.NEUTRAL,
                modifier = Modifier.fillMaxWidth(),
                icon = Lucide.RefreshCw,
                enabled = !mobileSession.activity.isLoadingActivityTransactions,
                loading = mobileSession.activity.isLoadingActivityTransactions,
                onClick = onRetry,
            )
        } else if (mobileSession.activity.isLoadingActivityTransactions) {
            Box(Modifier.fillMaxWidth().padding(TandemSpacing.medium), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(22.dp), color = tandemPalette.accent, strokeWidth = 2.dp)
            }
        }
    }
}
