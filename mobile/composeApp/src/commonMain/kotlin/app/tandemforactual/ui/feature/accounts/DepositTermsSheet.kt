@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.autoSaver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.data.planning.Compounding
import app.tandemforactual.data.planning.DepositTerms
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.ISO_DATE
import app.tandemforactual.ui.core.RATE_INPUT_MAX_LENGTH
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.ofState
import app.tandemforactual.ui.core.state.rememberAcrossPanes
import app.tandemforactual.ui.core.ui.DateField
import app.tandemforactual.ui.core.ui.amountOptions
import app.tandemforactual.ui.core.ui.formatRateBasisPoints
import app.tandemforactual.ui.core.ui.parseRateBasisPoints
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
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
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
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
    settings: BudgetDisplaySettings?,
): Result<DepositTerms> {
    val rateBasisPoints = parseRateBasisPoints(rate)
    val monthly = contribution.takeIf { it.isNotBlank() }?.let { parseAmountMinorUnits(it, settings) } ?: 0L
    val date = maturesOn.trim().takeIf { it.isNotEmpty() }
    val badAmount = contribution.isNotBlank() && (parseAmountMinorUnits(contribution, settings) ?: -1) < 0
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

private data class DepositDraft(
    val rate: String,
    val compounding: Compounding,
    val contribution: String,
    val maturesOn: String,
)

private val DepositDraftSaver =
    listSaver<DepositDraft, String>(
        save = { listOf(it.rate, it.compounding.name, it.contribution, it.maturesOn) },
        restore = { DepositDraft(it[0], Compounding.valueOf(it[1]), it[2], it[3]) },
    )

private fun depositDraft(
    terms: DepositTerms?,
    settings: BudgetDisplaySettings?,
) = DepositDraft(
    rate = terms?.rateBasisPoints?.let { formatRateBasisPoints(it).removeSuffix("%") }.orEmpty(),
    compounding = terms?.compounding ?: Compounding.QUARTERLY,
    contribution =
        terms
            ?.monthlyContributionMinor
            ?.takeIf { it > 0 }
            ?.let { formatAmount(it, settings) }
            .orEmpty(),
    maturesOn = terms?.maturesOn.orEmpty(),
)

@Composable
internal fun DepositTermsSheet(
    visible: Boolean,
    account: LiveAccountSummary,
    terms: DepositTerms?,
    state: AppState,
    onDismiss: () -> Unit,
    onSave: suspend (DepositTerms?) -> Boolean,
) {
    val settings = state.budgetDisplaySettings
    val panes = state.paneMemory
    var draft by panes.rememberAcrossPanes("deposit-draft", account.id, terms?.id, visible, saver = DepositDraftSaver.ofState()) {
        mutableStateOf(depositDraft(terms, settings))
    }
    var error by remember(terms?.id, visible) { mutableStateOf<StringResource?>(null) }
    val submit = rememberSubmitOnce()
    val save: (DepositTerms?) -> Unit = { saved ->
        submit.attempt { if (!onSave(saved)) error = Res.string.deposit_terms_change_failed }
    }
    val started = panes.rememberAcrossPanes("deposit-started", account.id, terms?.id, visible, saver = autoSaver<String>()) { "$draft" }
    val close = rememberDiscardChangesGuard("$draft" != started, onDismiss)
    TandemTaskSheet(visible = visible, onDismissRequest = close, onDismissed = {}) {
        SheetCard(
            header = { TandemModalHeader(account.name, onClose = close) },
            actions = {
                DepositTermsActions(canRemove = terms != null, saving = submit.running, onRemove = { save(null) }) {
                    val id = terms?.id ?: Uuid.random().toString()
                    val result = with(draft) { depositTermsFrom(id, account.id, rate, compounding, contribution, maturesOn, settings) }
                    error = (result.exceptionOrNull() as? DepositTermsProblem)?.text
                    result.getOrNull()?.let(save)
                }
            },
        ) {
            DepositFields(draft, settings) { draft = it }
            error?.let { InlineMessage(stringResource(it), InlineMessageKind.ERROR) }
        }
    }
}

@Composable
private fun DepositFields(
    draft: DepositDraft,
    settings: BudgetDisplaySettings?,
    onChange: (DepositDraft) -> Unit,
) {
    TextFieldCard(
        stringResource(Res.string.accounts_deposit_yearly_rate),
        draft.rate,
        { onChange(draft.copy(rate = it.take(RATE_INPUT_MAX_LENGTH))) },
        TextFieldOptions(
            placeholder = formatRateBasisPoints(SAMPLE_YEARLY_RATE_BASIS_POINTS).removeSuffix("%"),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        ),
    )
    WrappingFilterPills(compoundingLabels(), draft.compounding, { onChange(draft.copy(compounding = it)) })
    TextFieldCard(
        stringResource(Res.string.accounts_deposit_added_monthly),
        draft.contribution,
        { onChange(draft.copy(contribution = it)) },
        settings.amountOptions(),
    )
    DateField(
        stringResource(Res.string.accounts_deposit_matures_on),
        draft.maturesOn.ifBlank { null },
        stringResource(Res.string.accounts_deposit_no_maturity),
    ) { onChange(draft.copy(maturesOn = it.orEmpty())) }
}

@Composable
private fun DepositTermsActions(
    canRemove: Boolean,
    saving: Boolean,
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
            loading = saving,
            onClick = onSave,
        )
    }
}

private const val SAMPLE_YEARLY_RATE_BASIS_POINTS = 725
