@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.ui.core.BUDGET_MONTH_RECORD
import app.tandemforactual.ui.core.MONTH_LENGTH
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.applyBudgetTemplate
import app.tandemforactual.ui.core.session.budget.queuedMonthHistory
import app.tandemforactual.ui.core.session.budget.queuedMonthSummary
import app.tandemforactual.ui.core.session.budgetActionFeedbackMessage
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.AutoAssignChange
import app.tandemforactual.ui.core.state.AutoAssignRule
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.state.maskAmount
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.monthBefore
import app.tandemforactual.ui.core.state.planAutoAssign
import app.tandemforactual.ui.core.state.waitingActivityFor
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.rememberTandemHaptics
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SheetActions
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.auto_assign_amount
import app.tandemforactual.ui.generated.resources.auto_assign_left
import app.tandemforactual.ui.generated.resources.auto_assign_nothing
import app.tandemforactual.ui.generated.resources.auto_assign_nothing_to_assign
import app.tandemforactual.ui.generated.resources.auto_assign_title
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Shares out the money left to budget this month by the chosen rule. Every change is previewed first and applied as
 * one edit, never assigning more than is left.
 */
@Composable
internal fun AutoAssignSheet(
    visible: Boolean,
    state: AppState,
    mobileSession: TandemMobileSession,
    month: LiveBudgetMonthSummary?,
    onDismiss: () -> Unit,
) {
    val available = month?.toBudgetMinor ?: 0
    var rule by remember { mutableStateOf(AutoAssignRule.COVER_OVERSPENDING) }
    var history by remember { mutableStateOf<List<LiveBudgetMonthSummary>>(emptyList()) }
    LaunchedEffect(visible, state.selectedBudgetId, state.selectedMonthId) {
        if (!visible) return@LaunchedEffect
        mobileSession.feedback.clearBudgetActionMessage()
        history = loadHistory(state, mobileSession)
    }
    val changes = remember(rule, month, history, available) { month?.let { planAutoAssign(rule, it, history, available) }.orEmpty() }
    val scope = rememberCoroutineScope()
    val haptics = rememberTandemHaptics()
    TandemChoiceDialog(visible = visible, onDismissRequest = onDismiss) {
        SheetCard(
            maxWidth = 460.dp,
            header = {
                TandemModalHeader(stringResource(Res.string.auto_assign_title), onClose = onDismiss)
            },
            actions = {
                SheetActions(
                    label =
                        if (changes.isEmpty()) {
                            stringResource(Res.string.auto_assign_nothing_to_assign)
                        } else {
                            stringResource(Res.string.auto_assign_amount, state.maskedCurrency(changes.sumOf { it.addedMinor }))
                        },
                    onClick = {
                        scope.launch {
                            val applied =
                                mobileSession.budgetEdits.applyBudgetTemplate(
                                    state.selectedBudgetId,
                                    state.selectedMonthId,
                                    changes.map { it.categoryId to it.toMinor },
                                    state.encryptedPassword.takeIf { it.isNotBlank() },
                                )
                            haptics.performResult(applied)
                            if (applied) onDismiss()
                        }
                    },
                    enabled = changes.isNotEmpty() && !state.readOnlyMode && !mobileSession.isPerformingBudgetAction,
                    loading = mobileSession.isPerformingBudgetAction,
                    icon = Lucide.Check,
                )
            },
        ) {
            Text(
                stringResource(Res.string.auto_assign_left, state.maskedCurrency(available)),
                color = tandemPalette.muted,
                fontSize = TandemTypography.label,
                style = tabularTextStyle,
            )
            WrappingFilterPills(AutoAssignRule.entries.map { it to stringResource(it.label) }, rule, { rule = it })
            Text(stringResource(rule.detail), color = tandemPalette.muted, fontSize = TandemTypography.label)
            AutoAssignPreview(state, changes)
            budgetActionFeedbackMessage(mobileSession)
        }
    }
}

/** Each category the rule would add to, and by how much. */
@Composable
private fun AutoAssignPreview(
    state: AppState,
    lines: List<AutoAssignChange>,
) {
    if (lines.isEmpty()) {
        Text(stringResource(Res.string.auto_assign_nothing), color = tandemPalette.muted, fontSize = TandemTypography.body)
        return
    }
    Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
        lines.forEachIndexed { index, line ->
            if (index > 0) DividerLine()
            ListRow(
                line.name,
                leading = RowLeading.Category(line.categoryId, line.name),
                trailing = state.maskAmount("+${state.formatCurrency(line.addedMinor)}"),
                options = ListRowOptions(showChevron = false, dense = true),
            )
        }
    }
}

/** The three months before the selected one, as far as this device has them, most recent first. */
private suspend fun loadHistory(
    state: AppState,
    mobileSession: TandemMobileSession,
): List<LiveBudgetMonthSummary> {
    val repository = mobileSession.repository ?: return emptyList()
    val selected = state.selectedMonthId.takeIf { it.length >= MONTH_LENGTH } ?: return emptyList()
    val budgetId = state.selectedBudgetId
    val queue = mobileSession.budgetQueue
    val monthIds = generateSequence(monthBefore(selected), ::monthBefore).take(ASSIGN_HISTORY_MONTHS).toList()
    val activity = mobileSession.waitingActivityFor(budgetId)
    val history = queue.queuedMonthHistory(repository, budgetId, monthIds, activity)
    return monthIds.mapNotNull { monthId ->
        val record = history.firstOrNull { it.recordId == monthId } ?: repository.findRecord(budgetId, BUDGET_MONTH_RECORD, monthId)
        queue.queuedMonthSummary(budgetId, record, mobileSession.categoryRecords, mobileSession.categoryGroupRecords, history, activity)
    }
}

private const val ASSIGN_HISTORY_MONTHS = 3
