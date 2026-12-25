@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.RetirementTargets
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.AUD_CURRENCY_CODE
import app.tandemforactual.ui.core.CAD_CURRENCY_CODE
import app.tandemforactual.ui.core.EUR_CURRENCY_CODE
import app.tandemforactual.ui.core.GBP_CURRENCY_CODE
import app.tandemforactual.ui.core.INR_CURRENCY_CODE
import app.tandemforactual.ui.core.USD_CURRENCY_CODE
import app.tandemforactual.ui.core.format.hundredthsText
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.toHundredths
import app.tandemforactual.ui.core.state.rememberBudgetChoice
import app.tandemforactual.ui.core.state.rememberBudgetFlag
import app.tandemforactual.ui.core.ui.OnOpened
import app.tandemforactual.ui.core.ui.toRateBasisPoints
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.sheets.SheetActions
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemTaskSheet
import app.tandemforactual.ui.design.sheets.rememberFormDiscardGuard
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.budgetMoneySpec
import app.tandemforactual.ui.design.templates.percentSpec
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_optional
import app.tandemforactual.ui.generated.resources.retirement_outlook_private
import app.tandemforactual.ui.generated.resources.retirement_outlook_save
import app.tandemforactual.ui.generated.resources.retirement_rate_rule
import app.tandemforactual.ui.generated.resources.retirement_targets_error
import app.tandemforactual.ui.generated.resources.retirement_targets_rate
import app.tandemforactual.ui.generated.resources.retirement_targets_salary
import app.tandemforactual.ui.generated.resources.retirement_targets_salary_hint
import app.tandemforactual.ui.generated.resources.retirement_targets_title
import org.jetbrains.compose.resources.stringResource

/** The symbol plan amounts use for [currency], or null to show its code. */
internal fun planCurrencySymbol(currency: String): String? =
    when (currency) {
        USD_CURRENCY_CODE -> "$"
        CAD_CURRENCY_CODE -> "CA$"
        INR_CURRENCY_CODE -> "₹"
        GBP_CURRENCY_CODE -> "£"
        EUR_CURRENCY_CODE -> "€"
        AUD_CURRENCY_CODE -> "A$"
        else -> null
    }

/**
 * How to show and read the targets' salary when it's kept in [currency]: the budget's [settings] for the budget's own
 * currency, otherwise [currency]'s symbol with two decimals, as plan amounts are kept.
 */
internal fun salarySettings(
    settings: BudgetDisplaySettings?,
    currency: String,
    budgetCurrency: String,
): BudgetDisplaySettings? {
    if (currency == budgetCurrency) return settings
    val symbol = planCurrencySymbol(currency)
    return BudgetDisplaySettings(
        currencyCode = currency,
        currencySymbol = symbol ?: currency,
        currencyFractionDigits = 2,
        numberFormat = settings?.numberFormat,
        hideFraction = false,
        currencySymbolPosition = "before",
        currencySpaceBetweenAmountAndSymbol = symbol == null,
    )
}

/**
 * The saved [targets] with the [rate] and [salary] as typed, the salary kept in [currency], or null when either can't be
 * read. A blank salary clears it.
 */
internal fun typedTargets(
    targets: RetirementTargets,
    rate: String?,
    salary: String?,
    currency: String,
): RetirementTargets? {
    val basisPoints = rate.toRateBasisPoints() ?: return null
    val salaryMinor = if (salary == null) null else salary.toHundredths()?.takeIf { it > 0 } ?: return null
    return targets.copy(
        targetSavingsRateBasisPoints = basisPoints,
        salaryMinor = salaryMinor,
        salaryCurrency = salaryMinor?.let { currency },
    )
}

/** The targets as typed, whether the last save was refused, and how many were tried. */
private class TargetsDraft(
    rateState: MutableState<String?>,
    salaryState: MutableState<String?>,
    invalidState: MutableState<Boolean>,
) {
    var rate by rateState
    var salary by salaryState
    var invalid by invalidState
    var attempts by mutableIntStateOf(0)
    val rateWrong: Boolean get() = invalid && rate.toRateBasisPoints() == null
}

/**
 * Edits the savings rate target and the salary to measure it against, typed in [salaryCurrency] with [settings]; kept in
 * Tandem's encrypted planning records only.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RetirementTargetsSheet(
    visible: Boolean,
    targets: RetirementTargets,
    settings: BudgetDisplaySettings?,
    salaryCurrency: String,
    saving: SaveState,
    onDismiss: () -> Unit,
    onSave: (RetirementTargets) -> Unit,
) {
    val budgetId = saving.budgetId
    val startRate = targets.targetSavingsRateBasisPoints.toLong().hundredthsText()
    val rate = rememberBudgetChoice(budgetId, "targets-rate") { startRate }
    val salary = rememberBudgetChoice(budgetId, "targets-salary") { targets.salaryMinor?.hundredthsText() }
    val invalid = rememberBudgetFlag(budgetId, "targets-invalid")
    val draft = remember(rate, salary, invalid) { TargetsDraft(rate, salary, invalid) }
    OnOpened(visible, budgetId, "targets-open") {
        draft.rate = startRate
        draft.salary = targets.salaryMinor?.hundredthsText()
        draft.invalid = false
    }
    val inView = remember { BringIntoViewRequester() }
    LaunchedEffect(draft.attempts) { if (draft.invalid) inView.bringIntoView() }
    ProvideNumberKeypad(settings.numberSeparators()) { keypad ->
        val close = rememberFormDiscardGuard(visible, listOf(draft.rate, draft.salary, keypad.sumWaiting), onDiscard = onDismiss)
        TandemTaskSheet(visible = visible, onDismissRequest = close, onDismissed = {}) {
            SheetCard(
                header = { TandemModalHeader(stringResource(Res.string.retirement_targets_title), onClose = close) },
                actions = {
                    NumberKeypadSlot()
                    SheetActions(
                        label = stringResource(Res.string.retirement_outlook_save),
                        onClick = {
                            if (!keypad.commit()) return@SheetActions
                            val typed = typedTargets(targets, draft.rate, draft.salary, salaryCurrency)
                            draft.invalid = typed == null
                            draft.attempts++
                            typed?.let(onSave)
                        },
                        enabled = saving.enabled,
                        loading = saving.running,
                    )
                },
            ) {
                TargetsFields(draft, settings, inView)
                Text(stringResource(Res.string.retirement_outlook_private), color = tandemPalette.muted, fontSize = TandemTypography.label)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TargetsFields(
    draft: TargetsDraft,
    settings: BudgetDisplaySettings?,
    inView: BringIntoViewRequester,
) {
    val problem = stringResource(Res.string.retirement_targets_error).takeIf { draft.invalid }
    FormNumberField(
        "targets.rate",
        stringResource(Res.string.retirement_targets_rate),
        percentSpec(),
        draft.rate,
        {
            draft.rate = it
            draft.invalid = false
        },
        modifier = if (draft.rateWrong) Modifier.bringIntoViewRequester(inView) else Modifier,
        error = problem.takeIf { draft.rateWrong },
    )
    Text(stringResource(Res.string.retirement_rate_rule), color = tandemPalette.muted, fontSize = TandemTypography.label)
    FormNumberField(
        "targets.salary",
        stringResource(Res.string.retirement_targets_salary),
        budgetMoneySpec(settings),
        draft.salary,
        {
            draft.salary = it
            draft.invalid = false
        },
        modifier = if (draft.invalid && !draft.rateWrong) Modifier.bringIntoViewRequester(inView) else Modifier,
        placeholder = stringResource(Res.string.retirement_optional),
        error = problem.takeIf { !draft.rateWrong },
    )
    Text(
        stringResource(Res.string.retirement_targets_salary_hint),
        color = tandemPalette.muted,
        fontSize = TandemTypography.label,
    )
}
