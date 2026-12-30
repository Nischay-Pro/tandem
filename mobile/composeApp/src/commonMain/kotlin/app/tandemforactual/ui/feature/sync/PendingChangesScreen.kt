@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.COMPLETE_ACTION
import app.tandemforactual.ui.core.CREATE_ACTION
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.EDIT_ACTION
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.PAYEE_ID_FIELD
import app.tandemforactual.ui.core.POST_ACTION
import app.tandemforactual.ui.core.RESTART_ACTION
import app.tandemforactual.ui.core.SKIP_ACTION
import app.tandemforactual.ui.core.UNPOST_ACTION
import app.tandemforactual.ui.core.UNSKIP_ACTION
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.navigation.openScheduleChange
import app.tandemforactual.ui.core.platform.DeviceConnectivity
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.maskedSignedCurrency
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.PageLazyColumn
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_change_note_changed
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
import app.tandemforactual.ui.generated.resources.sync_pending_waiting_count
import app.tandemforactual.ui.generated.resources.sync_review_item
import app.tandemforactual.ui.generated.resources.sync_schedule_action_complete
import app.tandemforactual.ui.generated.resources.sync_schedule_action_create
import app.tandemforactual.ui.generated.resources.sync_schedule_action_edit
import app.tandemforactual.ui.generated.resources.sync_schedule_action_post
import app.tandemforactual.ui.generated.resources.sync_schedule_action_restart
import app.tandemforactual.ui.generated.resources.sync_schedule_action_skip
import app.tandemforactual.ui.generated.resources.sync_schedule_action_unpost
import app.tandemforactual.ui.generated.resources.sync_schedule_action_unskip
import app.tandemforactual.ui.generated.resources.sync_scheduled_payment
import app.tandemforactual.ui.generated.resources.sync_section_activity
import app.tandemforactual.ui.generated.resources.sync_section_budget
import app.tandemforactual.ui.generated.resources.sync_section_scheduled
import app.tandemforactual.ui.generated.resources.sync_status_offline_nothing_waiting
import app.tandemforactual.ui.generated.resources.sync_status_offline_waiting
import app.tandemforactual.ui.generated.resources.sync_sync_changes
import app.tandemforactual.ui.generated.resources.sync_syncing
import app.tandemforactual.ui.generated.resources.sync_transaction_fallback
import app.tandemforactual.ui.generated.resources.sync_try_connecting_again
import app.tandemforactual.ui.generated.resources.sync_value_delete
import app.tandemforactual.ui.generated.resources.sync_value_uncategorized
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.WalletCards
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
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
    val deviceOnline by DeviceConnectivity.online.collectAsState()
    val offline = deviceOnline == false || mobileSession.serverUnreachable
    val budgetReplaced = state.selectedBudgetId in mobileSession.replacedBudgets
    val syncNow = onSyncNow.takeUnless { budgetReplaced }

    PageLazyColumn {
        item(key = "pending-changes-heading") {
            Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
                SyncPageHeading(
                    eyebrow = stringResource(Res.string.sync_eyebrow),
                    title = pendingChangesTitle(pendingCount, reviewCount, offline),
                    detail = pendingChangesDetail(pendingCount, reviewCount, offline, budgetReplaced),
                )
                if (pendingCount >
                    0
                ) {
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
): String =
    stringResource(
        when {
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
): String =
    when {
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
                    val transaction = liveTransactions.firstOrNull { it.recordId == operation.recordId }
                    PendingChangeRow(
                        title =
                            transaction?.payee?.let(
                                state.conflictPrivacy::name,
                            ) ?: stringResource(Res.string.sync_transaction_fallback),
                        summary = pendingTransactionSummary(operation, transaction, state, mobileSession),
                        icon = ConceptIcons.transaction,
                        showDivider = index > 0,
                        onClick = {
                            mobileSession.clearTransactionWriteMessage()
                            state.selectedConflictOperationId = operation.operationId
                            navigation.open(AppRoute.UNCERTAIN_WRITE)
                        },
                    )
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
                    val schedule = liveSchedules.firstOrNull { it.id == operation.recordId }
                    PendingChangeRow(
                        title = schedule?.name?.let(state.conflictPrivacy::name) ?: stringResource(Res.string.sync_scheduled_payment),
                        summary = pendingScheduleSummary(operation.action, schedule, state),
                        icon = Lucide.CalendarClock,
                        showDivider = index > 0,
                        onClick = {
                            openScheduleChange(state, navigation, operation, operation.budgetId in mobileSession.replacedBudgets)
                        },
                    )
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
                    val operation = mobileSession.pendingWrites.firstOrNull { it.operationId == mutation.operationId }
                    val itemName = budgetMutationItemName(mutation, operation, mobileSession, liveBudgetMonth)
                    PendingChangeRow(
                        title = pendingBudgetMutationTitle(itemName),
                        summary = budgetMutationPendingSummary(mutation, state, mobileSession),
                        icon = if (mutation.kind == BudgetReorderKind.MOVE_BUDGET_MONEY) Lucide.ArrowLeftRight else Lucide.WalletCards,
                        amountChanges = reviewedAmountChanges(operation, mutation, state, mobileSession),
                        showDivider = index > 0,
                        onClick = {
                            state.selectedConflictOperationId = mutation.operationId
                            navigation.open(AppRoute.UNCERTAIN_WRITE)
                        },
                    )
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

@Composable
internal fun PendingChangeRow(
    title: String,
    summary: String,
    icon: ImageVector,
    amountChanges: List<BudgetAmountChange> = emptyList(),
    showDivider: Boolean,
    extension: Boolean = false,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    Column {
        if (showDivider) DividerLine()
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.sync_review_item, title), onClick = onClick)
                .padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.small),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(TandemShapes.medium))
                    .background(palette.accent.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = palette.accent)
            }
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall),
            ) {
                if (amountChanges.isNotEmpty()) {
                    amountChanges.forEach { change ->
                        AmountTransitionLine(change)
                    }
                    if (amountChanges.any { it.hidden }) HiddenValuesNote()
                } else {
                    Text(
                        title,
                        color = palette.text,
                        fontSize = TandemTypography.compactBody,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (summary.isNotBlank()) {
                        Text(
                            summary,
                            color = palette.muted,
                            fontSize = TandemTypography.caption,
                        )
                    }
                    if (extension) ExtensionChangeLabel()
                }
            }
            Icon(Lucide.ChevronRight, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = palette.muted)
        }
    }
}

@Composable
private fun pendingTransactionSummary(
    operation: OutboxOperationEntity,
    transaction: TransactionItem?,
    state: AppState,
    mobileSession: TandemMobileSession,
): String {
    val patch = runCatching { Json.parseToJsonElement(operation.patchJson) as? JsonObject }.getOrNull()
    val privacy = state.conflictPrivacy
    val details =
        buildList {
            patch?.longValue(AMOUNT_FIELD)?.let { add(state.maskedSignedCurrency(it)) }
            val categoryId = patch?.stringValue(CATEGORY_FIELD) ?: patch?.stringValue(CATEGORY_ID_FIELD)
            categoryId?.let { id ->
                add(mobileSession.categoryRecords.shownName(id, privacy) ?: stringResource(Res.string.sync_value_uncategorized))
            }
            val payeeId = patch?.stringValue(PAYEE_FIELD) ?: patch?.stringValue(PAYEE_ID_FIELD)
            payeeId?.let { id -> add(mobileSession.storedPayeeRecords.shownName(id, privacy) ?: unnamedPayee(id)) }
            patch?.stringValue(DATE_FIELD)?.let { add(formatLiveDate(it)) }
            if (patch?.containsKey(NOTES_FIELD) == true) add(stringResource(Res.string.sync_change_note_changed))
        }
    return details.take(2).joinToString(" · ").ifBlank {
        if (operation.action == LocalWriteAction.DELETE.name) {
            stringResource(Res.string.sync_value_delete)
        } else {
            transaction?.let { state.maskedSignedCurrency(it.amountMinorUnits) }.orEmpty()
        }
    }
}

@Composable
private fun pendingScheduleSummary(
    action: String,
    schedule: LiveScheduleSummary?,
    state: AppState,
): String =
    listOfNotNull(
        when (action) {
            SKIP_ACTION -> stringResource(Res.string.sync_schedule_action_skip)
            POST_ACTION -> stringResource(Res.string.sync_schedule_action_post)
            UNPOST_ACTION -> stringResource(Res.string.sync_schedule_action_unpost)
            UNSKIP_ACTION -> stringResource(Res.string.sync_schedule_action_unskip)
            EDIT_ACTION -> stringResource(Res.string.sync_schedule_action_edit)
            CREATE_ACTION -> stringResource(Res.string.sync_schedule_action_create)
            DELETE_ACTION -> stringResource(Res.string.sync_value_delete)
            COMPLETE_ACTION -> stringResource(Res.string.sync_schedule_action_complete)
            RESTART_ACTION -> stringResource(Res.string.sync_schedule_action_restart)
            else -> null
        },
        schedule?.amountMinor?.let(state::maskedCurrency),
        schedule?.nextDate?.let(::formatLiveDate),
    ).joinToString(" · ")
