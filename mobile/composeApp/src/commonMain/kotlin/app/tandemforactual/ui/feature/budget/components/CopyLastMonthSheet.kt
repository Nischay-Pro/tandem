@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.data.queued.queuedBudgetRows
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.ui.core.BUDGET_MONTH_RECORD
import app.tandemforactual.ui.core.TRACKING_BUDGET_TYPE
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.copiedBudgets
import app.tandemforactual.ui.core.session.budget.copyBudgetMonth
import app.tandemforactual.ui.core.session.budget.countedMutationsFor
import app.tandemforactual.ui.core.session.budget.queuedMonthSummary
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.monthBefore
import app.tandemforactual.ui.core.state.queuedEdits
import app.tandemforactual.ui.core.state.waitingActivityFor
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_cancel
import app.tandemforactual.ui.generated.resources.budget_copy
import app.tandemforactual.ui.generated.resources.budget_copy_last_month
import app.tandemforactual.ui.generated.resources.budget_copy_last_month_question
import app.tandemforactual.ui.generated.resources.budget_copy_preview
import app.tandemforactual.ui.generated.resources.budget_copy_preview_none
import app.tandemforactual.ui.generated.resources.budget_copy_undo_hint
import app.tandemforactual.ui.generated.resources.budget_copying
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Confirmation sheet that replaces this month's amounts with last month's. */
@Composable
internal fun CopyLastMonthSheet(
    visible: Boolean,
    state: AppState,
    mobileSession: TandemMobileSession,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    TandemTaskSheet(
        visible = visible,
        onDismissRequest = { if (!mobileSession.isPerformingBudgetAction) onDismiss() },
        onDismissed = {},
    ) {
        SheetCard(
            header = {
                TandemModalHeader(
                    title = stringResource(Res.string.budget_copy_last_month),
                    leadingIcon = Lucide.Copy,
                    enabled = !mobileSession.isPerformingBudgetAction,
                    onClose = { if (!mobileSession.isPerformingBudgetAction) onDismiss() },
                )
            },
            actions = {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TandemActionButton(
                        stringResource(Res.string.budget_cancel),
                        TandemActionButtonTone.NEUTRAL,
                        modifier = Modifier.weight(1f),
                        enabled = !mobileSession.isPerformingBudgetAction,
                    ) { onDismiss() }
                    TandemActionButton(
                        stringResource(if (mobileSession.isPerformingBudgetAction) Res.string.budget_copying else Res.string.budget_copy),
                        TandemActionButtonTone.DESTRUCTIVE,
                        modifier = Modifier.weight(1f),
                        enabled = !state.readOnlyMode && !mobileSession.isPerformingBudgetAction,
                        loading = mobileSession.isPerformingBudgetAction,
                    ) {
                        scope.launch {
                            val written = mobileSession.queuedMonthCopy(state)?.budgets
                            val copied =
                                mobileSession.budgetEdits.copyBudgetMonth(
                                    state.selectedBudgetId,
                                    state.selectedMonthId,
                                    state.encryptedPassword.takeIf { it.isNotBlank() },
                                    written?.keys.orEmpty(),
                                )
                            if (copied) onDismiss()
                        }
                    }
                }
            },
        ) {
            CopyLastMonthBody(visible, state, mobileSession)
        }
    }
}

@Composable
private fun CopyLastMonthBody(
    visible: Boolean,
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val preview by rememberCopyLastMonthPreview(state, mobileSession, visible)
    Text(
        stringResource(Res.string.budget_copy_last_month_question, state.selectedMonth),
        color = tandemPalette.muted,
        fontSize = TandemTypography.body,
    )
    preview?.let {
        Text(copyPreviewText(it, state), color = tandemPalette.text, fontSize = TandemTypography.body, style = tabularTextStyle)
    }
    InlineMessage(stringResource(Res.string.budget_copy_undo_hint), InlineMessageKind.INFO)
    budgetActionFeedbackMessage(mobileSession)
}

/** How many categories Copy last month changes, and the month's budgeted total before and after. */
internal data class CopyLastMonthPreview(
    val changed: Int,
    val beforeMinor: Long,
    val afterMinor: Long,
)

/** What writing the [copied] amounts into [thisMonth] changes; "Budgeted" leaves income out unless [includeIncome]. */
internal fun copyLastMonthPreview(
    thisMonth: LiveBudgetMonthSummary,
    copied: Map<String, Long>,
    includeIncome: Boolean,
): CopyLastMonthPreview {
    val current = thisMonth.groups.filter { includeIncome || !it.isIncome }.flatMap { it.categories }
    val after = current.map { copied[it.id] ?: it.assignedMinor }
    return CopyLastMonthPreview(
        changed = current.zip(after).count { (category, amount) -> category.assignedMinor != amount },
        beforeMinor = current.sumOf { it.assignedMinor },
        afterMinor = after.sum(),
    )
}

/**
 * What Copy last month writes once the queue reaches it. Actual copies last month's budget rows as they stand then, so
 * the device's synced [copied] amounts give way to [lastMonth]'s budgets with the queued edits, for the categories with a
 * row by then: the synced ones and [rows], the ones queued edits give one. Categories the queue hides or deletes are
 * left out, and income unless [includeIncome].
 */
internal fun queuedCopiedBudgets(
    copied: Map<String, Long>,
    lastMonth: LiveBudgetMonthSummary?,
    rows: Set<String>,
    includeIncome: Boolean,
): Map<String, Long> {
    lastMonth ?: return copied
    return lastMonth.groups
        .filter { includeIncome || !it.isIncome }
        .flatMap { it.categories }
        .filter { it.id in copied || it.id in rows }
        .associate { it.id to it.assignedMinor }
}

/** The month Copy last month writes into, and the [budgets] it writes there. */
private class QueuedMonthCopy(
    val thisMonth: LiveBudgetMonthSummary,
    val budgets: Map<String, Long>,
    val tracking: Boolean,
)

@Composable
private fun rememberCopyLastMonthPreview(
    state: AppState,
    mobileSession: TandemMobileSession,
    open: Boolean,
) = produceState<CopyLastMonthPreview?>(null, open, state.selectedBudgetId, state.selectedMonthId) {
    if (!open) return@produceState
    value = mobileSession.queuedMonthCopy(state)?.let { copyLastMonthPreview(it.thisMonth, it.budgets, it.tracking) }
}

/** What Copy last month writes if it's queued now; null when the device's copy can't be read. */
private suspend fun TandemMobileSession.queuedMonthCopy(state: AppState): QueuedMonthCopy? {
    val repository = repository ?: return null
    val budgetId = state.selectedBudgetId
    val month = state.selectedMonthId
    val copied = budgetEdits.copiedBudgets(budgetId, month, state.encryptedPassword.takeIf { it.isNotBlank() }) ?: return null
    val records = repository.observeRecords(budgetId, BUDGET_MONTH_RECORD).first()
    val queue = budgetQueue
    val activity = waitingActivityFor(budgetId)
    val summary = { monthId: String ->
        val record = records.firstOrNull { it.recordId == monthId }
        queue.queuedMonthSummary(budgetId, record, categoryRecords, categoryGroupRecords, records, activity)
    }
    val thisMonth = summary(month) ?: return null
    val tracking = state.budgetDisplaySettings?.budgetType == TRACKING_BUDGET_TYPE
    val lastMonthId = monthBefore(month)
    val rows = queuedBudgetRows(queue.countedMutationsFor(budgetId).queuedEdits(), lastMonthId)
    return QueuedMonthCopy(thisMonth, queuedCopiedBudgets(copied, summary(lastMonthId), rows, tracking), tracking)
}

@Composable
private fun copyPreviewText(
    preview: CopyLastMonthPreview,
    state: AppState,
): String =
    if (preview.changed == 0) {
        stringResource(Res.string.budget_copy_preview_none)
    } else {
        pluralStringResource(
            Res.plurals.budget_copy_preview,
            preview.changed,
            preview.changed,
            state.maskedCurrency(preview.beforeMinor),
            state.maskedCurrency(preview.afterMinor),
        )
    }
