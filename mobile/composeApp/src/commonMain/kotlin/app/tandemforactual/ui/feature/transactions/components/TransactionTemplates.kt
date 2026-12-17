@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.planning.TransactionTemplate
import app.tandemforactual.ui.core.CLOSED_FIELD
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.savePlanningWithUndo
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.maskAmount
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.design.buttons.TouchTarget
import app.tandemforactual.ui.design.buttons.TouchTargetAction
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_keep_template
import app.tandemforactual.ui.generated.resources.transactions_remove
import app.tandemforactual.ui.generated.resources.transactions_remove_template
import app.tandemforactual.ui.generated.resources.transactions_remove_template_message
import app.tandemforactual.ui.generated.resources.transactions_remove_template_title
import app.tandemforactual.ui.generated.resources.transactions_save_as_template
import app.tandemforactual.ui.generated.resources.transactions_template_change_failed
import app.tandemforactual.ui.generated.resources.transactions_template_removed
import kotlin.math.abs
import kotlin.uuid.Uuid
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The new transaction as a template, or null while it has no payee or amount, or is a transfer or split. */
internal fun templateFromForm(
    state: AppState,
    id: String,
): TransactionTemplate? {
    if (state.transactionType == TRANSFER || state.transactionSplit != null) return null
    val amount = state.parseAmountMinorUnits(state.transactionAmount)?.let { abs(it) }?.takeIf { it > 0 } ?: return null
    val payee = state.transactionPayee.trim().takeIf { it.isNotEmpty() } ?: return null
    val categoryId = state.newTransactionCategoryId.ifBlank { null }
    return TransactionTemplate(
        id,
        state.newTransactionPayeeId.ifBlank { null },
        payee,
        amount,
        state.transactionType == INCOME,
        categoryId,
        state.transactionCategory.takeIf { categoryId != null },
        state.newTransactionAccountId.ifBlank { null },
    )
}

/** Fills the new transaction from [template], keeping the current account when the template's is closed or gone. */
internal fun AppState.applyTemplate(
    template: TransactionTemplate,
    accounts: List<BudgetRecordEntity>,
) {
    transactionType = if (template.income) INCOME else SPENDING
    transactionAmount = formatAmount(template.amountMinor)
    transactionPayee = template.payeeName
    newTransactionPayeeId = template.payeeId.orEmpty()
    newTransactionCategoryId = template.categoryId.orEmpty()
    transactionCategory = template.categoryName.orEmpty()
    val account =
        accounts.firstOrNull { record ->
            record.recordId == template.accountId && !record.localDeleted && record.recordBody()?.booleanValue(CLOSED_FIELD) != true
        }
    account?.recordName()?.let { name ->
        newTransactionAccountId = account.recordId
        transactionAccount = name
    }
}

/** Saved one-tap entries above the form: tap one to fill the form, long-press to remove it, or save this one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TransactionTemplatesRow(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val templates = mobileSession.planning.transactionTemplates
    val current = templateFromForm(state, "")
    var pendingDelete by remember { mutableStateOf<TransactionTemplate?>(null) }
    var failed by remember { mutableStateOf(false) }
    if (templates.isEmpty() && current == null && pendingDelete == null) return
    val scope = rememberCoroutineScope()
    val budgetId = state.selectedBudgetId
    if (templates.isNotEmpty() || current != null) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            templates.forEach { template ->
                TemplateChip(
                    "${template.payeeName} · ${state.maskAmount(state.formatAmount(template.amountMinor))}",
                    onLongClick = { pendingDelete = template },
                ) { state.applyTemplate(template, mobileSession.accountRecords) }
            }
            if (current != null && templates.none { it.payeeName == current.payeeName && it.amountMinor == current.amountMinor }) {
                TemplateChip(stringResource(Res.string.transactions_save_as_template)) {
                    val saved = current.copy(id = Uuid.random().toString())
                    scope.launch { failed = !mobileSession.planning.saveTransactionTemplate(budgetId, saved) }
                }
            }
        }
    }
    pendingDelete?.let { template ->
        DestructiveConfirmationDialog(
            title = stringResource(Res.string.transactions_remove_template_title),
            message =
                stringResource(
                    Res.string.transactions_remove_template_message,
                    template.payeeName,
                    state.maskAmount(state.formatAmount(template.amountMinor)),
                ),
            confirmLabel = stringResource(Res.string.transactions_remove),
            dismissLabel = stringResource(Res.string.transactions_keep_template),
            onDismissRequest = { pendingDelete = null },
        ) {
            pendingDelete = null
            scope.launch {
                val message = uiText(Res.string.transactions_template_removed, template.payeeName)
                val delete = suspend { mobileSession.planning.deleteTransactionTemplate(budgetId, template.id) }
                failed = !mobileSession.savePlanningWithUndo(budgetId, message, delete)
            }
        }
    }
    if (failed) InlineMessage(stringResource(Res.string.transactions_template_change_failed), InlineMessageKind.ERROR)
}

@Composable
private fun TemplateChip(
    label: String,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    val removeLabel = stringResource(Res.string.transactions_remove_template).takeIf { onLongClick != null }
    TouchTarget(TouchTargetAction(onClick, onLongClick = onLongClick, onLongClickLabel = removeLabel)) { pressed ->
        Text(
            label,
            Modifier
                .clip(CircleShape)
                .background(palette.raised)
                .then(pressed)
                .padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.small),
            color = palette.text,
            fontSize = TandemTypography.compactBody,
        )
    }
}
