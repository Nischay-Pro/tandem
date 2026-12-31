@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.autoSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.Compounding
import app.tandemforactual.data.planning.DepositTerms
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.ISO_DATE
import app.tandemforactual.ui.core.format.hundredthsText
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.toHundredths
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.forBudget
import app.tandemforactual.ui.core.state.ofState
import app.tandemforactual.ui.core.state.readSaved
import app.tandemforactual.ui.core.state.rememberAcrossPanes
import app.tandemforactual.ui.core.ui.ChangedElsewhereNotice
import app.tandemforactual.ui.core.ui.DateField
import app.tandemforactual.ui.core.ui.DropWhenSourceChanged
import app.tandemforactual.ui.core.ui.SheetRestore
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.core.ui.toRateBasisPoints
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.sheets.ConfirmedDestructiveButton
import app.tandemforactual.ui.design.sheets.DestructiveConfirmation
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.sheets.rememberDiscardChangesGuard
import app.tandemforactual.ui.design.templates.FieldProblem
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProblemField
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.budgetMoneySpec
import app.tandemforactual.ui.design.templates.percentSpec
import app.tandemforactual.ui.design.templates.rememberFieldProblem
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_deposit_added_monthly
import app.tandemforactual.ui.generated.resources.accounts_deposit_amount_problem
import app.tandemforactual.ui.generated.resources.accounts_deposit_date_problem
import app.tandemforactual.ui.generated.resources.accounts_deposit_matures_on
import app.tandemforactual.ui.generated.resources.accounts_deposit_no_maturity
import app.tandemforactual.ui.generated.resources.accounts_deposit_rate_problem
import app.tandemforactual.ui.generated.resources.accounts_deposit_yearly_rate
import app.tandemforactual.ui.generated.resources.deposit_terms_change_failed
import app.tandemforactual.ui.generated.resources.deposit_terms_remove
import app.tandemforactual.ui.generated.resources.deposit_terms_remove_confirm
import app.tandemforactual.ui.generated.resources.deposit_terms_remove_dismiss
import app.tandemforactual.ui.generated.resources.deposit_terms_remove_message
import app.tandemforactual.ui.generated.resources.deposit_terms_remove_title
import app.tandemforactual.ui.generated.resources.deposit_terms_save
import kotlin.uuid.Uuid
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The deposit the form describes, or the first thing to fix. */
internal fun depositTermsFrom(
    id: String,
    accountId: String,
    rate: String,
    compounding: Compounding,
    contribution: String,
    maturesOn: String,
): Result<DepositTerms> {
    val rateBasisPoints = rate.ifEmpty { null }.toRateBasisPoints()
    val monthly = contribution.toHundredths() ?: 0L
    val date = maturesOn.trim().takeIf { it.isNotEmpty() }
    val badAmount = contribution.isNotBlank() && (contribution.toHundredths() ?: -1) < 0
    val problem =
        when {
            rateBasisPoints == null || rateBasisPoints < 0 -> Res.string.accounts_deposit_rate_problem
            badAmount -> Res.string.accounts_deposit_amount_problem
            date != null && !ISO_DATE.matches(date) -> Res.string.accounts_deposit_date_problem
            else -> null
        }
    if (problem != null) return Result.failure(DepositTermsProblem(problem))
    if (rateBasisPoints == null) return Result.failure(DepositTermsProblem(Res.string.accounts_deposit_rate_problem))
    return Result.success(DepositTerms(id, accountId, rateBasisPoints, compounding, monthly, date))
}

internal data class DepositDraft(
    val rate: String,
    val compounding: Compounding,
    val contribution: String,
    val maturesOn: String,
)

internal val DepositDraftSaver =
    Saver<DepositDraft, Any>(
        save = { listOf(it.rate, it.compounding.name, it.contribution, it.maturesOn) },
        restore = { saved ->
            readSaved(saved) {
                val rate = string()
                val compoundingName = string()
                val compounding = Compounding.entries.firstOrNull { it.name == compoundingName }
                val contribution = string()
                val maturesOn = string()
                compounding?.let { DepositDraft(rate, it, contribution, maturesOn) }
            }
        },
    )

private fun depositDraft(terms: DepositTerms?) =
    DepositDraft(
        rate =
            terms
                ?.rateBasisPoints
                ?.toLong()
                ?.hundredthsText()
                .orEmpty(),
        compounding = terms?.compounding ?: Compounding.QUARTERLY,
        contribution =
            terms
                ?.monthlyContributionMinor
                ?.takeIf { it > 0 }
                ?.hundredthsText()
                .orEmpty(),
        maturesOn = terms?.maturesOn.orEmpty(),
    )

@Composable
internal fun DepositTermsSheet(
    visible: Boolean,
    account: LiveAccountSummary,
    terms: DepositTerms?,
    state: AppState,
    restore: SheetRestore,
    onDismiss: () -> Unit,
    onSave: suspend (DepositTerms?) -> Boolean,
) {
    val settings = state.budgetDisplaySettings
    val panes = state.paneMemory
    val fresh = depositDraft(terms)
    val draftSaver = DepositDraftSaver.ofState().forBudget(restore.budgetId)
    var draft by panes.rememberAcrossPanes("deposit-draft", account.id, restore.count, saver = draftSaver) { mutableStateOf(fresh) }
    var error by remember(terms?.id, visible) { mutableStateOf<StringResource?>(null) }
    val problem = rememberFieldProblem(visible)
    val submit = rememberSubmitOnce()
    val save: (DepositTerms?) -> Unit = { saved ->
        submit.attempt { if (!onSave(saved)) error = Res.string.deposit_terms_change_failed }
    }
    val started = panes.rememberAcrossPanes("deposit-started", account.id, restore.count, saver = autoSaver<String>()) { "$draft" }
    DropWhenSourceChanged(visible, restore, started, "$fresh")
    val close = rememberDiscardChangesGuard("$draft" != started, onDismiss)
    ProvideNumberKeypad(settings.numberSeparators()) { keypad ->
        TandemTaskSheet(visible = visible, onDismissRequest = close, onDismissed = {}) {
            SheetCard(
                header = { TandemModalHeader(maskedName(account.name), onClose = close) },
                actions = {
                    NumberKeypadSlot()
                    DepositTermsActions(terms != null, submit.running, restore.recordsRead, onRemove = { save(null) }) {
                        if (!keypad.commit()) return@DepositTermsActions
                        val id = terms?.id ?: Uuid.random().toString()
                        val result = with(draft) { depositTermsFrom(id, account.id, rate, compounding, contribution, maturesOn) }
                        error = null
                        val refused = (result.exceptionOrNull() as? DepositTermsProblem)?.text
                        problem.settle(refused, refused?.let(::depositProblemField))
                        result.getOrNull()?.let(save)
                    }
                },
            ) {
                ChangedElsewhereNotice(restore)
                DepositFields(draft, settings, problem) { draft = it }
                error?.let { InlineMessage(stringResource(it), InlineMessageKind.ERROR) }
            }
        }
    }
}

@Composable
private fun DepositFields(
    draft: DepositDraft,
    settings: BudgetDisplaySettings?,
    problem: FieldProblem,
    onChange: (DepositDraft) -> Unit,
) {
    FormNumberField(
        "deposit.rate",
        stringResource(Res.string.accounts_deposit_yearly_rate),
        percentSpec(),
        draft.rate.ifEmpty { null },
        { onChange(draft.copy(rate = it.orEmpty())) },
        placeholder = SAMPLE_YEARLY_RATE_BASIS_POINTS.toLong().hundredthsText(),
        problem = problem,
    )
    WrappingFilterPills(compoundingLabels(), draft.compounding, { onChange(draft.copy(compounding = it)) })
    FormNumberField(
        "deposit.contribution",
        stringResource(Res.string.accounts_deposit_added_monthly),
        budgetMoneySpec(settings),
        draft.contribution.ifEmpty { null },
        { onChange(draft.copy(contribution = it.orEmpty())) },
        problem = problem,
    )
    ProblemField(problem, DEPOSIT_MATURES) { edited ->
        DateField(
            stringResource(Res.string.accounts_deposit_matures_on),
            draft.maturesOn.ifBlank { null },
            stringResource(Res.string.accounts_deposit_no_maturity),
        ) {
            edited()
            onChange(draft.copy(maturesOn = it.orEmpty()))
        }
    }
}

private const val DEPOSIT_MATURES = "deposit.matures"

/** The field a refusal from [depositTermsFrom] is about. */
internal fun depositProblemField(problem: StringResource): String =
    when (problem) {
        Res.string.accounts_deposit_rate_problem -> "deposit.rate"
        Res.string.accounts_deposit_amount_problem -> "deposit.contribution"
        else -> DEPOSIT_MATURES
    }

@Composable
private fun DepositTermsActions(
    canRemove: Boolean,
    saving: Boolean,
    loaded: Boolean,
    onRemove: () -> Unit,
    onSave: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        if (canRemove) {
            ConfirmedDestructiveButton(
                stringResource(Res.string.deposit_terms_remove),
                DestructiveConfirmation(
                    stringResource(Res.string.deposit_terms_remove_title),
                    stringResource(Res.string.deposit_terms_remove_message),
                    stringResource(Res.string.deposit_terms_remove_confirm),
                    stringResource(Res.string.deposit_terms_remove_dismiss),
                ),
                Modifier.weight(1f),
                enabled = !saving,
                onConfirm = onRemove,
            )
        }
        TandemActionButton(
            stringResource(Res.string.deposit_terms_save),
            TandemActionButtonTone.PRIMARY,
            Modifier.weight(1f),
            enabled = loaded,
            loading = saving,
            onClick = onSave,
        )
    }
}

private const val SAMPLE_YEARLY_RATE_BASIS_POINTS = 725
