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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.ui.core.AMOUNT_FIELD
import app.tandemforactual.ui.core.CATEGORY_FIELD
import app.tandemforactual.ui.core.CATEGORY_ID_FIELD
import app.tandemforactual.ui.core.CLEARED_FIELD
import app.tandemforactual.ui.core.COMPLETE_ACTION
import app.tandemforactual.ui.core.CONFLICT_STATUS
import app.tandemforactual.ui.core.CREATE_ACTION
import app.tandemforactual.ui.core.DATE_FIELD
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.EDIT_ACTION
import app.tandemforactual.ui.core.NOTES_FIELD
import app.tandemforactual.ui.core.PAYEE_FIELD
import app.tandemforactual.ui.core.PAYEE_ID_FIELD
import app.tandemforactual.ui.core.POST_ACTION
import app.tandemforactual.ui.core.RECONCILED_FIELD
import app.tandemforactual.ui.core.REJECTED_STATUS
import app.tandemforactual.ui.core.RESTART_ACTION
import app.tandemforactual.ui.core.SKIP_ACTION
import app.tandemforactual.ui.core.UNPOST_ACTION
import app.tandemforactual.ui.core.UNSKIP_ACTION
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.navigation.openScheduleChange
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetMutationStatusLabel
import app.tandemforactual.ui.core.session.decodeBudgetReorderQueue
import app.tandemforactual.ui.core.session.schedules.scheduleRestoreRefusal
import app.tandemforactual.ui.core.session.shownStatus
import app.tandemforactual.ui.core.session.waitsForNewerChoice
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.longValue
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.maskedSignedCurrency
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.core.state.writeStatusLabel
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_change_amount
import app.tandemforactual.ui.generated.resources.sync_change_category
import app.tandemforactual.ui.generated.resources.sync_change_count
import app.tandemforactual.ui.generated.resources.sync_change_date
import app.tandemforactual.ui.generated.resources.sync_change_delete_transaction
import app.tandemforactual.ui.generated.resources.sync_change_marked_cleared
import app.tandemforactual.ui.generated.resources.sync_change_marked_reconciled
import app.tandemforactual.ui.generated.resources.sync_change_marked_uncleared
import app.tandemforactual.ui.generated.resources.sync_change_marked_unreconciled
import app.tandemforactual.ui.generated.resources.sync_change_notes_updated
import app.tandemforactual.ui.generated.resources.sync_change_payee
import app.tandemforactual.ui.generated.resources.sync_change_transaction_edit
import app.tandemforactual.ui.generated.resources.sync_needs_review
import app.tandemforactual.ui.generated.resources.sync_review_item
import app.tandemforactual.ui.generated.resources.sync_schedule_fallback_name
import app.tandemforactual.ui.generated.resources.sync_schedule_fallback_title
import app.tandemforactual.ui.generated.resources.sync_schedule_summary_complete
import app.tandemforactual.ui.generated.resources.sync_schedule_summary_create
import app.tandemforactual.ui.generated.resources.sync_schedule_summary_delete
import app.tandemforactual.ui.generated.resources.sync_schedule_summary_edit
import app.tandemforactual.ui.generated.resources.sync_schedule_summary_post
import app.tandemforactual.ui.generated.resources.sync_schedule_summary_restart
import app.tandemforactual.ui.generated.resources.sync_schedule_summary_review
import app.tandemforactual.ui.generated.resources.sync_schedule_summary_skip
import app.tandemforactual.ui.generated.resources.sync_schedule_summary_unpost
import app.tandemforactual.ui.generated.resources.sync_schedule_summary_unskip
import app.tandemforactual.ui.generated.resources.sync_schedule_title_complete
import app.tandemforactual.ui.generated.resources.sync_schedule_title_create
import app.tandemforactual.ui.generated.resources.sync_schedule_title_delete
import app.tandemforactual.ui.generated.resources.sync_schedule_title_edit
import app.tandemforactual.ui.generated.resources.sync_schedule_title_post
import app.tandemforactual.ui.generated.resources.sync_schedule_title_restart
import app.tandemforactual.ui.generated.resources.sync_schedule_title_skip
import app.tandemforactual.ui.generated.resources.sync_schedule_title_unpost
import app.tandemforactual.ui.generated.resources.sync_schedule_title_unskip
import app.tandemforactual.ui.generated.resources.sync_transaction_fallback
import app.tandemforactual.ui.generated.resources.sync_value_uncategorized
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.CloudAlert
import com.composables.icons.lucide.Lucide
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Rows for every transaction, schedule action and budget edit that needs a decision. */
@Composable
internal fun SyncNeedsReviewSection(
    work: SyncCenterWork,
    attentionCount: Int,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    liveTransactions: List<TransactionItem>,
    liveBudgetMonth: LiveBudgetMonthSummary?,
    liveSchedules: List<LiveScheduleSummary>,
) {
    val transactionsNeedingReview = work.transactionsNeedingReview
    val schedulesNeedingReview = work.schedulesNeedingReview
    val budgetMutationReviews = work.budgetMutationReviews
    SyncChangeSection(
        title = stringResource(Res.string.sync_needs_review),
        detail = pluralStringResource(Res.plurals.sync_change_count, attentionCount, attentionCount),
    ) {
        transactionsNeedingReview.forEachIndexed { index, operation ->
            val transaction = liveTransactions.firstOrNull { it.recordId == operation.recordId }
            SyncChangeRow(
                title = transaction?.payee?.let { maskedName(it) } ?: stringResource(Res.string.sync_transaction_fallback),
                summary = transactionChangeSummary(operation, transaction, state, mobileSession),
                status = stringResource(writeStatusLabel(operation.status)),
                isRejected = operation.status == REJECTED_STATUS,
                attention = true,
                showDivider = index > 0,
                onClick = {
                    mobileSession.clearTransactionWriteMessage()
                    state.selectedConflictOperationId = operation.operationId
                    navigation.open(
                        if (operation.status == CONFLICT_STATUS) AppRoute.CONFLICT_REVIEW else AppRoute.UNCERTAIN_WRITE,
                    )
                },
            )
        }
        schedulesNeedingReview.forEachIndexed { index, operation ->
            val schedule = liveSchedules.firstOrNull { it.id == operation.recordId }
            SyncChangeRow(
                title = scheduleActionTitle(operation.action, schedule?.name ?: savedScheduleName(operation)),
                summary =
                    scheduleRestoreRefusal(operation.lastErrorCode.takeIf { operation.status == REJECTED_STATUS })?.resolve()
                        ?: listOfNotNull(
                            scheduleActionSummary(operation.action, schedule, state),
                            if (schedule == null) savedScheduleDetail(operation, state, mobileSession) else null,
                        ).joinToString(" · "),
                status = stringResource(writeStatusLabel(operation.shownStatus)),
                isRejected = operation.status == REJECTED_STATUS && !operation.waitsForNewerChoice(),
                attention = true,
                showDivider = transactionsNeedingReview.isNotEmpty() || index > 0,
                onClick = {
                    openScheduleChange(state, navigation, operation, operation.budgetId in mobileSession.replacedBudgets)
                },
            )
        }
        BudgetMutationReviewRows(
            budgetMutationReviews,
            transactionsNeedingReview.isNotEmpty() || schedulesNeedingReview.isNotEmpty(),
            state,
            mobileSession,
            navigation,
            liveBudgetMonth,
        )
        HeldEntryRows(work.heldEntries, work.attentionCount > work.heldEntries.size, state, mobileSession)
    }
}

@Composable
private fun BudgetMutationReviewRows(
    reviews: List<OutboxOperationEntity>,
    afterOtherRows: Boolean,
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    liveBudgetMonth: LiveBudgetMonthSummary?,
) {
    reviews.forEachIndexed { index, operation ->
        val mutation = decodeBudgetReorderQueue(operation.patchJson).moves.singleOrNull()
        val itemName = budgetMutationItemName(mutation, operation, mobileSession, liveBudgetMonth)
        SyncChangeRow(
            title = itemName,
            summary =
                mutation?.let { budgetMutationPendingSummary(it, state, mobileSession) }
                    ?: budgetMutationTitle(operation.action, itemName),
            status = stringResource(budgetMutationStatusLabel(operation)),
            isRejected = operation.status == REJECTED_STATUS && !operation.waitsForNewerChoice(),
            attention = true,
            showDivider = afterOtherRows || index > 0,
            onClick = {
                state.selectedConflictOperationId = operation.operationId
                navigation.open(AppRoute.UNCERTAIN_WRITE)
            },
        )
    }
}

@Composable
internal fun SyncChangeRow(
    title: String,
    summary: String,
    status: String,
    isRejected: Boolean,
    attention: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    val statusColor =
        when {
            isRejected -> palette.negative
            attention -> palette.warning
            else -> palette.syncing
        }
    Column {
        if (showDivider) DividerLine()
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.sync_review_item, title), onClick = onClick)
                .padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.medium),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(TandemShapes.medium))
                    .background(statusColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (attention) Lucide.CloudAlert else Lucide.Cloud,
                    contentDescription = null,
                    modifier = Modifier.size(TandemIconSize.medium),
                    tint = statusColor,
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
                Text(
                    title,
                    color = palette.text,
                    fontSize = TandemTypography.compactBody,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    summary,
                    color = palette.muted,
                    fontSize = TandemTypography.caption,
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
                Text(status, color = statusColor, fontSize = TandemTypography.micro, fontWeight = FontWeight.SemiBold)
                Icon(Lucide.ChevronRight, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = palette.muted)
            }
        }
    }
}

@Composable
private fun transactionChangeSummary(
    operation: OutboxOperationEntity,
    transaction: TransactionItem?,
    state: AppState,
    mobileSession: TandemMobileSession,
): String {
    val patch = runCatching { Json.parseToJsonElement(operation.patchJson) as? JsonObject }.getOrNull()
    val changes = patchChanges(patch, state, mobileSession)
    val change =
        changes.take(2).joinToString(" · ").ifBlank {
            stringResource(
                if (operation.action ==
                    LocalWriteAction.DELETE.name
                ) {
                    Res.string.sync_change_delete_transaction
                } else {
                    Res.string.sync_change_transaction_edit
                },
            )
        }
    return listOfNotNull(change, transactionIdentity(operation, transaction, state, mobileSession)).joinToString(" · ")
}

@Composable
private fun patchChanges(
    patch: JsonObject?,
    state: AppState,
    mobileSession: TandemMobileSession,
): List<String> =
    buildList {
        patch?.longValue(AMOUNT_FIELD)?.let { add(stringResource(Res.string.sync_change_amount, state.maskedSignedCurrency(it))) }
        val payeeId = patch?.stringValue(PAYEE_FIELD) ?: patch?.stringValue(PAYEE_ID_FIELD)
        payeeId?.let { add(stringResource(Res.string.sync_change_payee, shownPayee(it, mobileSession))) }
        val categoryId = patch?.stringValue(CATEGORY_FIELD) ?: patch?.stringValue(CATEGORY_ID_FIELD)
        categoryId?.let { add(stringResource(Res.string.sync_change_category, shownCategory(it, mobileSession))) }
        patch?.stringValue(DATE_FIELD)?.let { add(stringResource(Res.string.sync_change_date, formatLiveDate(it))) }
        if (patch?.containsKey(NOTES_FIELD) == true) add(stringResource(Res.string.sync_change_notes_updated))
        patch?.booleanValue(CLEARED_FIELD)?.let {
            add(stringResource(if (it) Res.string.sync_change_marked_cleared else Res.string.sync_change_marked_uncleared))
        }
        patch?.booleanValue(RECONCILED_FIELD)?.let {
            add(stringResource(if (it) Res.string.sync_change_marked_reconciled else Res.string.sync_change_marked_unreconciled))
        }
    }

/** A real name is masked while names are hidden; the words standing in for a missing one aren't names. */
@Composable
private fun shownPayee(
    id: String,
    mobileSession: TandemMobileSession,
): String {
    val name = mobileSession.storedPayeeRecords.firstOrNull { it.recordId == id }?.recordName()
    return name?.let { maskedName(it) } ?: unnamedPayee(id)
}

@Composable
private fun shownCategory(
    id: String,
    mobileSession: TandemMobileSession,
): String =
    mobileSession.categoryRecords
        .firstOrNull { it.recordId == id }
        ?.recordName()
        ?.let { maskedName(it) } ?: stringResource(Res.string.sync_value_uncategorized)

@Composable
internal fun scheduleActionTitle(
    action: String,
    scheduleName: String?,
): String {
    val name = scheduleName?.let { maskedName(it) } ?: stringResource(Res.string.sync_schedule_fallback_name)
    return when (action) {
        SKIP_ACTION -> stringResource(Res.string.sync_schedule_title_skip, name)
        POST_ACTION -> stringResource(Res.string.sync_schedule_title_post, name)
        UNPOST_ACTION -> stringResource(Res.string.sync_schedule_title_unpost, name)
        UNSKIP_ACTION -> stringResource(Res.string.sync_schedule_title_unskip, name)
        EDIT_ACTION -> stringResource(Res.string.sync_schedule_title_edit, name)
        CREATE_ACTION -> stringResource(Res.string.sync_schedule_title_create, name)
        DELETE_ACTION -> stringResource(Res.string.sync_schedule_title_delete, name)
        COMPLETE_ACTION -> stringResource(Res.string.sync_schedule_title_complete, name)
        RESTART_ACTION -> stringResource(Res.string.sync_schedule_title_restart, name)
        else -> stringResource(Res.string.sync_schedule_fallback_title)
    }
}

@Composable
private fun scheduleActionSummary(
    action: String,
    schedule: LiveScheduleSummary?,
    state: AppState,
): String {
    val amount = schedule?.amountMinor?.let(state::maskedCurrency)
    val date = schedule?.nextDate?.let(::formatLiveDate)
    return listOfNotNull(
        when (action) {
            SKIP_ACTION -> stringResource(Res.string.sync_schedule_summary_skip)
            POST_ACTION -> stringResource(Res.string.sync_schedule_summary_post)
            UNPOST_ACTION -> stringResource(Res.string.sync_schedule_summary_unpost)
            UNSKIP_ACTION -> stringResource(Res.string.sync_schedule_summary_unskip)
            DELETE_ACTION -> stringResource(Res.string.sync_schedule_summary_delete)
            COMPLETE_ACTION -> stringResource(Res.string.sync_schedule_summary_complete)
            RESTART_ACTION -> stringResource(Res.string.sync_schedule_summary_restart)
            EDIT_ACTION -> stringResource(Res.string.sync_schedule_summary_edit)
            CREATE_ACTION -> stringResource(Res.string.sync_schedule_summary_create)
            else -> null
        },
        amount,
        date,
    ).joinToString(" · ").ifBlank { stringResource(Res.string.sync_schedule_summary_review) }
}
