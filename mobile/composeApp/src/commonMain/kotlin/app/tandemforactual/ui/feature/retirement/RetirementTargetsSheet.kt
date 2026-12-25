@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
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

/**
 * Edits the savings rate target and the salary to measure it against, typed in [salaryCurrency] with [settings]; kept in
 * Tandem's encrypted planning records only.
 */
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
    var rate by rememberBudgetChoice(budgetId, "targets-rate") { startRate }
    var salary by rememberBudgetChoice(budgetId, "targets-salary") { targets.salaryMinor?.hundredthsText() }
    var invalid by rememberBudgetFlag(budgetId, "targets-invalid")
    OnOpened(visible, budgetId, "targets-open") {
        rate = startRate
        salary = targets.salaryMinor?.hundredthsText()
        invalid = false
    }
    ProvideNumberKeypad(settings.numberSeparators()) { keypad ->
        val close = rememberFormDiscardGuard(visible, listOf(rate, salary, keypad.sumWaiting), onDiscard = onDismiss)
        TandemTaskSheet(visible = visible, onDismissRequest = close, onDismissed = {}) {
            SheetCard(
                header = { TandemModalHeader(stringResource(Res.string.retirement_targets_title), onClose = close) },
                actions = {
                    NumberKeypadSlot()
                    SheetActions(
                        label = stringResource(Res.string.retirement_outlook_save),
                        onClick = {
                            if (!keypad.commit()) return@SheetActions
                            val typed = typedTargets(targets, rate, salary, salaryCurrency)
                            invalid = typed == null
                            typed?.let(onSave)
                        },
                        enabled = saving.enabled,
                        loading = saving.running,
                    )
                },
            ) {
                FormNumberField("targets.rate", stringResource(Res.string.retirement_targets_rate), percentSpec(), rate, { rate = it })
                Text(stringResource(Res.string.retirement_rate_rule), color = tandemPalette.muted, fontSize = TandemTypography.label)
                FormNumberField(
                    "targets.salary",
                    stringResource(Res.string.retirement_targets_salary),
                    budgetMoneySpec(settings),
                    salary,
                    { salary = it },
                    placeholder = stringResource(Res.string.retirement_optional),
                )
                Text(
                    stringResource(Res.string.retirement_targets_salary_hint),
                    color = tandemPalette.muted,
                    fontSize = TandemTypography.label,
                )
                if (invalid) InlineMessage(stringResource(Res.string.retirement_targets_error), InlineMessageKind.ERROR)
                Text(stringResource(Res.string.retirement_outlook_private), color = tandemPalette.muted, fontSize = TandemTypography.label)
            }
        }
    }
}
