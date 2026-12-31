@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.platform.DeviceConnectivity
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.UnsentRead
import app.tandemforactual.ui.core.session.unsentRead
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.PageLazyColumn
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_choose_budget_action
import app.tandemforactual.ui.generated.resources.sync_choose_budget_title
import app.tandemforactual.ui.generated.resources.sync_eyebrow
import app.tandemforactual.ui.generated.resources.sync_pending_all_saved
import app.tandemforactual.ui.generated.resources.sync_pending_choose_budget_detail
import app.tandemforactual.ui.generated.resources.sync_pending_detail_all_in_actual
import app.tandemforactual.ui.generated.resources.sync_pending_detail_replaced
import app.tandemforactual.ui.generated.resources.sync_pending_detail_review
import app.tandemforactual.ui.generated.resources.sync_pending_detail_saved
import app.tandemforactual.ui.generated.resources.sync_pending_more_saved
import app.tandemforactual.ui.generated.resources.sync_pending_review_in_center
import app.tandemforactual.ui.generated.resources.sync_pending_title_caught_up
import app.tandemforactual.ui.generated.resources.sync_pending_title_nothing_waiting
import app.tandemforactual.ui.generated.resources.sync_pending_title_pending
import app.tandemforactual.ui.generated.resources.sync_pending_unreadable
import app.tandemforactual.ui.generated.resources.sync_pending_waiting_count
import app.tandemforactual.ui.generated.resources.sync_saved_on_this_device
import app.tandemforactual.ui.generated.resources.sync_section_activity
import app.tandemforactual.ui.generated.resources.sync_section_budget
import app.tandemforactual.ui.generated.resources.sync_section_scheduled
import app.tandemforactual.ui.generated.resources.sync_status_offline_nothing_waiting
import app.tandemforactual.ui.generated.resources.sync_status_offline_waiting
import app.tandemforactual.ui.generated.resources.sync_sync_changes
import app.tandemforactual.ui.generated.resources.sync_syncing
import app.tandemforactual.ui.generated.resources.sync_try_connecting_again
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_checking
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PendingChangesScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    liveTransactions: List<TransactionItem>,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    liveSchedules: List<LiveScheduleSummary>,
    onSyncNow: (() -> Unit)?,
) {
    if (state.selectedBudgetId.isBlank()) {
        PageColumn {
            EmptyStateCard(
                stringResource(Res.string.sync_choose_budget_title),
                stringResource(Res.string.sync_pending_choose_budget_detail),
                actionLabel = stringResource(Res.string.sync_choose_budget_action),
                onAction = { navigation.open(AppRoute.SWITCH_BUDGET) },
            )
        }
        return
    }

    val work = syncCenterWork(state, mobileSession)
    val transactions = work.transactionsWaiting
    val schedules = work.schedulesWaiting
    val budgetMutations = work.budgetMutations
    val pendingCount = work.waitingCount
    val reviewCount = work.attentionCount
    val read = mobileSession.unsentRead(state.selectedBudgetId)
    val deviceOnline by DeviceConnectivity.online.collectAsState()
    val offline = deviceOnline == false || mobileSession.serverUnreachable
    val budgetReplaced = state.selectedBudgetId in mobileSession.replacedBudgets
    val syncNow = onSyncNow.takeUnless { budgetReplaced }

    PageLazyColumn {
        item(key = "pending-changes-heading") {
            Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
                SyncPageHeading(
                    eyebrow = stringResource(Res.string.sync_eyebrow),
                    title = pendingChangesTitle(pendingCount, reviewCount, offline, read),
                    detail = pendingChangesDetail(pendingCount, reviewCount, offline, budgetReplaced, read),
                )
                if (pendingCount > 0) {
                    SyncCountChip(stringResource(Res.string.sync_pending_waiting_count, pendingCount), tandemPalette.syncing)
                }
                if (pendingCount == 0 && reviewCount > 0) {
                    TandemActionButton(
                        stringResource(Res.string.sync_pending_review_in_center),
                        TandemActionButtonTone.PRIMARY,
                        Modifier.fillMaxWidth(),
                    ) { navigation.open(AppRoute.SYNC_CENTER) }
                }
            }
        }

        pendingTransactionItems(transactions, liveTransactions, state, mobileSession, navigation)

        pendingScheduleItems(schedules, liveSchedules, state, mobileSession, navigation)

        pendingBudgetItems(budgetMutations, liveBudgetMonth, state, mobileSession, navigation)

        pendingExtensionItems(work.extensionWaiting, navigation)
        val unlisted = pendingCount - transactions.size - schedules.size - budgetMutations.size - work.extensionWaiting.size
        if (unlisted > 0) {
            item(key = "pending-unlisted") {
                InlineMessage(pluralStringResource(Res.plurals.sync_pending_more_saved, unlisted, unlisted), InlineMessageKind.INFO)
            }
        }
        if (pendingCount > 0) {
            item(key = "pending-changes-footer") { PendingChangesFooter(pendingCount, mobileSession, offline, syncNow) }
        }
        item(key = "pending-changes-bottom-spacer") { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
internal fun pendingChangesTitle(
    pendingCount: Int,
    reviewCount: Int,
    offline: Boolean = false,
    read: UnsentRead = UnsentRead.DONE,
): String =
    stringResource(
        when {
            pendingCount == 0 && read == UnsentRead.UNDER_WAY -> Res.string.sync_uncertain_heading_checking
            pendingCount == 0 && read == UnsentRead.FAILED -> Res.string.sync_saved_on_this_device
            pendingCount > 0 -> Res.string.sync_pending_title_pending
            reviewCount > 0 || offline -> Res.string.sync_pending_title_nothing_waiting
            else -> Res.string.sync_pending_title_caught_up
        },
    )

@Composable
internal fun pendingChangesDetail(
    pendingCount: Int,
    reviewCount: Int,
    offline: Boolean = false,
    budgetReplaced: Boolean = false,
    read: UnsentRead = UnsentRead.DONE,
): String =
    when {
        pendingCount == 0 && read == UnsentRead.FAILED -> stringResource(Res.string.sync_pending_unreadable)
        pendingCount == 0 && reviewCount == 0 && read == UnsentRead.UNDER_WAY -> stringResource(Res.string.sync_pending_all_saved)
        pendingCount > 0 && budgetReplaced -> pluralStringResource(Res.plurals.sync_pending_detail_replaced, pendingCount, pendingCount)
        pendingCount > 0 && offline -> pluralStringResource(Res.plurals.sync_status_offline_waiting, pendingCount, pendingCount)
        pendingCount > 0 -> pluralStringResource(Res.plurals.sync_pending_detail_saved, pendingCount, pendingCount)
        reviewCount > 0 -> pluralStringResource(Res.plurals.sync_pending_detail_review, reviewCount, reviewCount)
        offline -> stringResource(Res.string.sync_status_offline_nothing_waiting)
        else -> stringResource(Res.string.sync_pending_detail_all_in_actual)
    }

private fun LazyListScope.pendingTransactionItems(
    transactions: List<OutboxOperationEntity>,
    liveTransactions: List<TransactionItem>,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    if (transactions.isNotEmpty()) {
        item(key = "pending-transactions-section") {
            SyncChangeSection(stringResource(Res.string.sync_section_activity), transactions.size.toString()) {
                transactions.forEachIndexed { index, operation ->
                    PendingTransactionRow(operation, index > 0, liveTransactions, state, mobileSession, navigation)
                }
            }
        }
    }
}

private fun LazyListScope.pendingScheduleItems(
    schedules: List<OutboxOperationEntity>,
    liveSchedules: List<LiveScheduleSummary>,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    if (schedules.isNotEmpty()) {
        item(key = "pending-schedules-section") {
            SyncChangeSection(stringResource(Res.string.sync_section_scheduled), schedules.size.toString()) {
                schedules.forEachIndexed { index, operation ->
                    PendingScheduleRow(operation, index > 0, liveSchedules, state, mobileSession, navigation)
                }
            }
        }
    }
}

private fun LazyListScope.pendingBudgetItems(
    budgetMutations: List<QueuedBudgetReorder>,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    if (budgetMutations.isNotEmpty()) {
        item(key = "pending-budget-section") {
            SyncChangeSection(stringResource(Res.string.sync_section_budget), budgetMutations.size.toString()) {
                budgetMutations.forEachIndexed { index, mutation ->
                    PendingBudgetRow(mutation, index > 0, liveBudgetMonth, state, mobileSession, navigation)
                }
            }
        }
    }
}

/** The saved-on-device note, why the last sync failed and the sync button under the pending changes. */
@Composable
private fun PendingChangesFooter(
    pendingCount: Int,
    mobileSession: TandemMobileSession,
    offline: Boolean,
    onSyncNow: (() -> Unit)?,
) {
    val isSyncing = mobileSession.isSyncing
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.large)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
            Icon(Lucide.Check, contentDescription = null, modifier = Modifier.size(TandemIconSize.small), tint = tandemPalette.positive)
            Text(stringResource(Res.string.sync_pending_all_saved), color = tandemPalette.muted, fontSize = TandemTypography.compactBody)
        }
        if (onSyncNow != null) {
            mobileSession.syncError?.takeUnless { isSyncing }?.let { InlineMessage(it.resolve(), InlineMessageKind.ERROR) }
            TandemActionButton(
                when {
                    isSyncing -> stringResource(Res.string.sync_syncing)
                    offline -> stringResource(Res.string.sync_try_connecting_again)
                    else -> pluralStringResource(Res.plurals.sync_sync_changes, pendingCount, pendingCount)
                },
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                enabled = !isSyncing,
                loading = isSyncing,
                onClick = onSyncNow,
            )
        }
    }
}
