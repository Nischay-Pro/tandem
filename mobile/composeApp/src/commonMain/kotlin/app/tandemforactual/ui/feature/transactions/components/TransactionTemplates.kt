@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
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
import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.planning.savePlanningWithUndo
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.maskAmount
import app.tandemforactual.ui.core.state.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.state.unlinkReplacedEntry
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TouchTarget
import app.tandemforactual.ui.design.buttons.TouchTargetAction
import app.tandemforactual.ui.design.feedback.AnimatedReveal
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
import com.composables.icons.lucide.BookmarkPlus
import com.composables.icons.lucide.Lucide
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
    unlinkReplacedEntry()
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

/** Saved one-tap entries above the form, centred on every line: tap one to fill the form, or long-press to remove it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TransactionTemplatesRow(
    state: AppState,
    mobileSession: TandemMobileSession,
    templates: List<TransactionTemplate>,
    onResult: (succeeded: Boolean) -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<TransactionTemplate?>(null) }
    val scope = rememberCoroutineScope()
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        templates.forEach { template ->
            TemplateChip(
                "${maskedName(template.payeeName)} · ${state.maskAmount(state.formatAmount(template.amountMinor))}",
                onLongClick = { pendingDelete = template },
            ) { state.applyTemplate(template, mobileSession.accountRecords) }
        }
    }
    pendingDelete?.let { template ->
        DestructiveConfirmationDialog(
            title = stringResource(Res.string.transactions_remove_template_title),
            message =
                stringResource(
                    Res.string.transactions_remove_template_message,
                    maskedName(template.payeeName),
                    state.maskAmount(state.formatAmount(template.amountMinor)),
                ),
            confirmLabel = stringResource(Res.string.transactions_remove),
            dismissLabel = stringResource(Res.string.transactions_keep_template),
            onDismissRequest = { pendingDelete = null },
        ) {
            pendingDelete = null
            val budgetId = state.selectedBudgetId
            scope.launch {
                val message = uiText(Res.string.transactions_template_removed, named(template.payeeName))
                val delete = suspend { mobileSession.planning.deleteTransactionTemplate(budgetId, template.id) }
                onResult(mobileSession.savePlanningWithUndo(budgetId, message, delete))
            }
        }
    }
}

/**
 * Saves the form as a template. It keeps its place among the form's tools, so choosing a payee never moves the form,
 * and turns on once there's a payee and amount that isn't saved yet.
 */
@Composable
internal fun SaveTemplateButton(
    state: AppState,
    mobileSession: TandemMobileSession,
    onResult: (succeeded: Boolean) -> Unit,
) {
    val current =
        templateFromForm(state, "")?.takeIf { form ->
            mobileSession.planning.transactionTemplates.none { it.payeeName == form.payeeName && it.amountMinor == form.amountMinor }
        }
    val scope = rememberCoroutineScope()
    TandemActionButton(
        stringResource(Res.string.transactions_save_as_template),
        TandemActionButtonTone.NEUTRAL,
        icon = Lucide.BookmarkPlus,
        enabled = current != null,
    ) {
        current?.let { template ->
            val saved = template.copy(id = Uuid.random().toString())
            val budgetId = state.selectedBudgetId
            scope.launch {
                onResult(
                    mobileSession.finishing(budgetId) { budget -> mobileSession.planning.saveTransactionTemplate(budget, saved) },
                )
            }
        }
    }
}

/** Why the last template change didn't go through. */
@Composable
internal fun TemplateChangeFailedMessage(failed: Boolean) {
    AnimatedReveal(visible = failed) {
        InlineMessage(stringResource(Res.string.transactions_template_change_failed), InlineMessageKind.ERROR)
    }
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
