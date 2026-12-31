@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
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
import app.tandemforactual.ui.core.navigation.openScheduleChange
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
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_change_note_changed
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
import app.tandemforactual.ui.generated.resources.sync_transaction_fallback
import app.tandemforactual.ui.generated.resources.sync_value_delete
import app.tandemforactual.ui.generated.resources.sync_value_uncategorized
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.WalletCards
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PendingTransactionRow(
    operation: OutboxOperationEntity,
    showDivider: Boolean,
    liveTransactions: List<TransactionItem>,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    val transaction = liveTransactions.firstOrNull { it.recordId == operation.recordId }
    PendingChangeRow(
        title = transaction?.payee?.let(state.conflictPrivacy::name) ?: stringResource(Res.string.sync_transaction_fallback),
        summary = pendingTransactionSummary(operation, transaction, state, mobileSession),
        icon = ConceptIcons.transaction,
        showDivider = showDivider,
        onClick = {
            mobileSession.clearTransactionWriteMessage()
            state.selectedConflictOperationId = operation.operationId
            navigation.open(AppRoute.UNCERTAIN_WRITE)
        },
    )
}

@Composable
internal fun PendingScheduleRow(
    operation: OutboxOperationEntity,
    showDivider: Boolean,
    liveSchedules: List<LiveScheduleSummary>,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    val schedule = liveSchedules.firstOrNull { it.id == operation.recordId }
    PendingChangeRow(
        title = schedule?.name?.let(state.conflictPrivacy::name) ?: stringResource(Res.string.sync_scheduled_payment),
        summary = pendingScheduleSummary(operation.action, schedule, state),
        icon = Lucide.CalendarClock,
        showDivider = showDivider,
        onClick = { openScheduleChange(state, navigation, operation, operation.budgetId in mobileSession.replacedBudgets) },
    )
}

@Composable
internal fun PendingBudgetRow(
    mutation: QueuedBudgetReorder,
    showDivider: Boolean,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    val operation = mobileSession.pendingWrites.firstOrNull { it.operationId == mutation.operationId }
    val itemName = budgetMutationItemName(mutation, operation, mobileSession, liveBudgetMonth)
    PendingChangeRow(
        title = pendingBudgetMutationTitle(itemName),
        summary = budgetMutationPendingSummary(mutation, state, mobileSession),
        icon = if (mutation.kind == BudgetReorderKind.MOVE_BUDGET_MONEY) Lucide.ArrowLeftRight else Lucide.WalletCards,
        amountChanges = reviewedAmountChanges(operation, mutation, state, mobileSession),
        showDivider = showDivider,
        onClick = {
            state.selectedConflictOperationId = mutation.operationId
            navigation.open(AppRoute.UNCERTAIN_WRITE)
        },
    )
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
