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
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.ui.core.BUDGET_MONTH_RECORD
import app.tandemforactual.ui.core.TRACKING_BUDGET_TYPE
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.copiedBudgets
import app.tandemforactual.ui.core.session.budget.copyBudgetMonth
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.liveBudgetMonthSummary
import app.tandemforactual.ui.core.state.maskedCurrency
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
                            val copied =
                                mobileSession.budgetEdits.copyBudgetMonth(
                                    state.selectedBudgetId,
                                    state.selectedMonthId,
                                    state.encryptedPassword.takeIf { it.isNotBlank() },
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

@Composable
private fun rememberCopyLastMonthPreview(
    state: AppState,
    mobileSession: TandemMobileSession,
    open: Boolean,
) = produceState<CopyLastMonthPreview?>(null, open, state.selectedBudgetId, state.selectedMonthId) {
    val repository = mobileSession.repository
    if (!open || repository == null) return@produceState
    val budgetId = state.selectedBudgetId
    val month = state.selectedMonthId
    val copied = mobileSession.budgetEdits.copiedBudgets(budgetId, month, state.encryptedPassword.takeIf { it.isNotBlank() })
    val record = repository.observeRecords(budgetId, BUDGET_MONTH_RECORD).first().firstOrNull { it.recordId == month }
    val thisMonth = record?.let { liveBudgetMonthSummary(it, mobileSession.categoryRecords, mobileSession.categoryGroupRecords) }
    value =
        if (copied != null && thisMonth != null) {
            copyLastMonthPreview(thisMonth, copied, state.budgetDisplaySettings?.budgetType == TRACKING_BUDGET_TYPE)
        } else {
            null
        }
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
