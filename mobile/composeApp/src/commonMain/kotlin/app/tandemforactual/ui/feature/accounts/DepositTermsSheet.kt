@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import app.tandemforactual.ui.design.sheets.rememberFormDiscardGuard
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
    var rate by rememberSaveable(terms?.id, visible) {
        mutableStateOf(terms?.rateBasisPoints?.let { formatRateBasisPoints(it).removeSuffix("%") }.orEmpty())
    }
    var compounding by rememberSaveable(terms?.id, visible) { mutableStateOf(terms?.compounding ?: Compounding.QUARTERLY) }
    var contribution by rememberSaveable(terms?.id, visible) {
        val monthly = terms?.monthlyContributionMinor?.takeIf { it > 0 }
        mutableStateOf(monthly?.let { formatAmount(it, settings) }.orEmpty())
    }
    var maturesOn by rememberSaveable(terms?.id, visible) { mutableStateOf(terms?.maturesOn.orEmpty()) }
    var error by remember(terms?.id, visible) { mutableStateOf<StringResource?>(null) }
    val submit = rememberSubmitOnce()
    val save: (DepositTerms?) -> Unit = { saved ->
        submit.attempt { if (!onSave(saved)) error = Res.string.deposit_terms_change_failed }
    }
    val fields = listOf(rate, compounding, contribution, maturesOn)
    val close = rememberFormDiscardGuard(terms?.id to visible, fields, saved = true, onDismiss)
    TandemTaskSheet(visible = visible, onDismissRequest = close, onDismissed = {}) {
        SheetCard(
            header = { TandemModalHeader(account.name, onClose = close) },
            actions = {
                DepositTermsActions(canRemove = terms != null, saving = submit.running, onRemove = { save(null) }) {
                    val id = terms?.id ?: Uuid.random().toString()
                    val result = depositTermsFrom(id, account.id, rate, compounding, contribution, maturesOn, settings)
                    error = (result.exceptionOrNull() as? DepositTermsProblem)?.text
                    result.getOrNull()?.let(save)
                }
            },
        ) {
            TextFieldCard(
                stringResource(Res.string.accounts_deposit_yearly_rate),
                rate,
                { rate = it.take(RATE_INPUT_MAX_LENGTH) },
                TextFieldOptions(
                    placeholder = formatRateBasisPoints(SAMPLE_YEARLY_RATE_BASIS_POINTS).removeSuffix("%"),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                ),
            )
            WrappingFilterPills(compoundingLabels(), compounding, { compounding = it })
            TextFieldCard(
                stringResource(Res.string.accounts_deposit_added_monthly),
                contribution,
                { contribution = it },
                settings.amountOptions(),
            )
            DateField(
                stringResource(Res.string.accounts_deposit_matures_on),
                maturesOn.ifBlank { null },
                stringResource(Res.string.accounts_deposit_no_maturity),
            ) { maturesOn = it.orEmpty() }
            error?.let { InlineMessage(stringResource(it), InlineMessageKind.ERROR) }
        }
    }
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
