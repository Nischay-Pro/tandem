@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.actual.SCHEDULE_POST_TRANSACTION_ID_FIELD
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.POST_ACTION
import app.tandemforactual.ui.core.SKIP_ACTION
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.session.schedules.isApplying
import app.tandemforactual.ui.core.session.schedules.manageBudgetSchedule
import app.tandemforactual.ui.core.session.schedules.undoScheduleDelete
import app.tandemforactual.ui.core.session.schedules.undoSchedulePost
import app.tandemforactual.ui.core.session.schedules.undoScheduleSkip
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.isPaidBy
import app.tandemforactual.ui.core.state.linkedScheduleDates
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.common_close
import app.tandemforactual.ui.generated.resources.schedule_delete
import app.tandemforactual.ui.generated.resources.schedule_delete_hint
import app.tandemforactual.ui.generated.resources.schedule_deleted_notice
import app.tandemforactual.ui.generated.resources.schedule_menu_edit
import app.tandemforactual.ui.generated.resources.schedule_menu_post_now
import app.tandemforactual.ui.generated.resources.schedule_menu_skip_next
import app.tandemforactual.ui.generated.resources.schedule_posted_notice
import app.tandemforactual.ui.generated.resources.schedule_skipped_notice
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.SkipForward
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.stringResource

/** A schedule sheet's title row: the schedule's name (or "Edit schedule" while [editing]) and a close button. */
@Composable
internal fun ScheduleSheetHeader(
    mobileSession: TandemMobileSession,
    title: String,
    editing: Boolean,
    onClose: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Icon(
            if (editing) Lucide.Pencil else Lucide.CalendarDays,
            contentDescription = null,
            modifier = Modifier.size(TandemIconSize.large),
            tint = tandemPalette.accent,
        )
        Text(
            if (editing) stringResource(Res.string.schedule_menu_edit) else title,
            modifier = Modifier.weight(1f),
            color = tandemPalette.text,
            fontSize = TandemTypography.sectionTitle,
            fontFamily = tandemAlloFamily(),
            fontWeight = FontWeight.Bold,
        )
        TandemIconButton(
            Lucide.X,
            stringResource(Res.string.common_close),
            sizeDp = 40,
            iconSizeDp = 18,
            containerColor = tandemPalette.raised,
            enabled = !mobileSession.isPerformingBudgetAction,
            onClick = onClose,
        )
    }
}

/** Points to the delete alert while it is open over the sheet. */
@Composable
internal fun ScheduleDeleteHint() {
    Text(
        stringResource(Res.string.schedule_delete_hint),
        color = tandemPalette.muted,
        fontSize = TandemTypography.body,
    )
}

/** Queues [schedule]'s post, [alreadyPosted] being how many transactions its date already has, and offers Undo. */
internal suspend fun TandemMobileSession.postScheduleWithUndo(
    budgetId: String,
    schedule: LiveScheduleSummary,
    alreadyPosted: Int,
    encryptionPassword: String?,
): Boolean {
    val transaction = buildJsonObject { put(SCHEDULE_POST_TRANSACTION_ID_FIELD, Uuid.random().toString()) }
    val posted =
        schedules.manageBudgetSchedule(
            budgetId,
            schedule.id,
            POST_ACTION,
            null,
            encryptionPassword,
            transaction,
            expectedNextDate = schedule.nextDate,
            expectedPosted = alreadyPosted,
        )
    if (!posted) return false
    val message = uiText(Res.string.schedule_posted_notice, schedule.name)
    transactions.showApplyingUndoNotice(message, budgetId, applying(budgetId, schedule.id)) {
        schedules.undoSchedulePost(budgetId, schedule.id, schedule.nextDate, transaction, encryptionPassword)
    }
    return true
}

/** Post now, asking first when the schedule's date already has a transaction linked to it. */
@Composable
private fun SchedulePostButton(
    state: AppState,
    mobileSession: TandemMobileSession,
    schedule: LiveScheduleSummary,
    scope: CoroutineScope,
    enabled: Boolean,
    onPosted: () -> Unit,
) {
    val records = mobileSession.transactionRecords
    val linked = remember(records, schedule.id) { linkedScheduleDates(records, schedule.id) }
    var confirming by remember(schedule.id) { mutableStateOf(false) }
    val post: () -> Unit = {
        confirming = false
        val alreadyPosted = linked.count { it == schedule.nextDate }
        scope.launch {
            val password = state.encryptedPassword.takeIf { it.isNotBlank() }
            if (mobileSession.postScheduleWithUndo(state.selectedBudgetId, schedule, alreadyPosted, password)) onPosted()
        }
    }
    TandemActionButton(
        stringResource(Res.string.schedule_menu_post_now),
        TandemActionButtonTone.PRIMARY,
        modifier = Modifier.fillMaxWidth(),
        icon = Lucide.CalendarDays,
        enabled = enabled,
        loading = mobileSession.isPerformingBudgetAction,
    ) {
        if (schedule.isPaidBy(linked)) {
            confirming = true
        } else {
            post()
        }
    }
    SchedulePostAgainDialog(confirming, schedule, onDismissRequest = { confirming = false }, onConfirm = post)
}

/** Queues [schedule]'s delete and offers Undo, which brings the schedule back exactly as it was. */
internal suspend fun TandemMobileSession.deleteScheduleWithUndo(
    budgetId: String,
    schedule: LiveScheduleSummary,
    encryptionPassword: String?,
): Boolean {
    if (!schedules.manageBudgetSchedule(budgetId, schedule.id, DELETE_ACTION, null, encryptionPassword)) return false
    val message = uiText(Res.string.schedule_deleted_notice, schedule.name)
    transactions.showApplyingUndoNotice(message, budgetId, applying(budgetId, schedule.id)) {
        schedules.undoScheduleDelete(budgetId, schedule.id, encryptionPassword)
    }
    return true
}

/** Queues the skip of [schedule]'s next date and offers Undo, which puts that date back. */
internal suspend fun TandemMobileSession.skipScheduleWithUndo(
    budgetId: String,
    schedule: LiveScheduleSummary,
    encryptionPassword: String?,
): Boolean {
    val skipped = schedule.nextDate
    if (!schedules.manageBudgetSchedule(
            budgetId,
            schedule.id,
            SKIP_ACTION,
            null,
            encryptionPassword,
            expectedNextDate = skipped,
        )
    ) {
        return false
    }
    val message = uiText(Res.string.schedule_skipped_notice, schedule.name, formatLiveDate(skipped))
    transactions.showApplyingUndoNotice(message, budgetId, applying(budgetId, schedule.id)) {
        schedules.undoScheduleSkip(budgetId, schedule.id, skipped, encryptionPassword)
    }
    return true
}

/** Holds a schedule notice's countdown until the action shows in the list. */
private fun TandemMobileSession.applying(
    budgetId: String,
    scheduleId: String,
): () -> Boolean = { schedules.isApplying(budgetId, scheduleId) }

/** Skip next date, which offers Undo once the skip is queued. */
@Composable
private fun ScheduleSkipButton(
    state: AppState,
    mobileSession: TandemMobileSession,
    schedule: LiveScheduleSummary,
    scope: CoroutineScope,
    enabled: Boolean,
    onSkipped: () -> Unit,
) {
    TandemActionButton(
        stringResource(Res.string.schedule_menu_skip_next),
        TandemActionButtonTone.NEUTRAL,
        modifier = Modifier.fillMaxWidth(),
        icon = Lucide.SkipForward,
        enabled = enabled,
        loading = mobileSession.isPerformingBudgetAction,
    ) {
        scope.launch {
            val password = state.encryptedPassword.takeIf { it.isNotBlank() }
            if (mobileSession.skipScheduleWithUndo(state.selectedBudgetId, schedule, password)) onSkipped()
        }
    }
}

/** A schedule's waiting changes and its post, skip, edit and delete buttons; [onPosted] runs once a post or skip is queued. */
@Composable
internal fun ScheduleActionMenu(
    state: AppState,
    mobileSession: TandemMobileSession,
    schedule: LiveScheduleSummary,
    scope: CoroutineScope,
    onPosted: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val schedules = mobileSession.schedules
    val pending = schedules.pendingScheduleActionsFor(state.selectedBudgetId, schedule.id)
    val blocked = pending.size > 1 || pending.any { !schedules.scheduleActionCanBeReplaced(it, schedule.nextDate) }
    val busy = mobileSession.isPerformingBudgetAction
    budgetActionFeedbackMessage(mobileSession)
    ScheduleLeftToActualNotice(schedule)
    pending.forEach { operation ->
        val actionLabel = schedules.scheduleActionStatusActionLabel(operation)
        InlineMessage(
            text = schedules.scheduleActionStatusMessage(operation).resolve(),
            kind = InlineMessageKind.WARNING,
            actionLabel = actionLabel?.resolve(),
            onAction = if (actionLabel != null) ({ schedules.performScheduleActionStatusAction(operation) }) else null,
        )
    }
    SchedulePostButton(state, mobileSession, schedule, scope, enabled = !busy && !blocked, onPosted = onPosted)
    if (schedule.canSkip) ScheduleSkipButton(state, mobileSession, schedule, scope, enabled = !busy && !blocked, onSkipped = onPosted)
    TandemActionButton(
        stringResource(Res.string.schedule_menu_edit),
        TandemActionButtonTone.NEUTRAL,
        Modifier.fillMaxWidth(),
        icon = Lucide.Pencil,
        enabled = !busy,
    ) {
        mobileSession.feedback.clearBudgetActionMessage()
        onEdit()
    }
    TandemActionButton(
        stringResource(Res.string.schedule_delete),
        TandemActionButtonTone.DESTRUCTIVE,
        Modifier.fillMaxWidth(),
        icon = Lucide.Trash2,
        enabled = !busy,
    ) {
        mobileSession.feedback.clearBudgetActionMessage()
        onDelete()
    }
}
