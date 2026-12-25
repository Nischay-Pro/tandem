@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.currency

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.data.planning.rateHistory
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.ISO_DATE
import app.tandemforactual.ui.core.RATE_FRACTION_DIGITS
import app.tandemforactual.ui.core.RATE_INTEGER_DIGITS
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.rememberBudgetText
import app.tandemforactual.ui.core.ui.DateField
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.sheets.ConfirmedDestructiveButton
import app.tandemforactual.ui.design.sheets.DestructiveConfirmation
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.decimalSpec
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.currency_date_invalid
import app.tandemforactual.ui.generated.resources.currency_rate_invalid
import app.tandemforactual.ui.generated.resources.currency_rate_title
import app.tandemforactual.ui.generated.resources.currency_save_rate
import app.tandemforactual.ui.generated.resources.exchange_rate_as_of
import app.tandemforactual.ui.generated.resources.exchange_rate_choose_date
import app.tandemforactual.ui.generated.resources.exchange_rate_earlier
import app.tandemforactual.ui.generated.resources.exchange_rate_earlier_row
import app.tandemforactual.ui.generated.resources.exchange_rate_explainer
import app.tandemforactual.ui.generated.resources.exchange_rate_field
import app.tandemforactual.ui.generated.resources.exchange_rate_remove_confirm
import app.tandemforactual.ui.generated.resources.exchange_rate_remove_dismiss
import app.tandemforactual.ui.generated.resources.exchange_rate_remove_message
import app.tandemforactual.ui.generated.resources.exchange_rate_remove_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ExchangeRateDialog(
    currency: String?,
    budgetCurrency: String,
    settings: BudgetDisplaySettings?,
    rates: List<ExchangeRate>,
    budgetId: String = "",
    onDismiss: () -> Unit,
    onSave: (ExchangeRate, Boolean) -> Unit,
) {
    val history = currency?.let { rateHistory(it, budgetCurrency, rates) }.orEmpty()
    val existing = history.lastOrNull()
    var rate by rememberBudgetText(budgetId, "rate-value", currency) { existing?.value?.let(::editableRate).orEmpty() }
    var date by rememberBudgetText(budgetId, "rate-date", currency) { platformTodayIsoDate() }
    var error by remember(currency) { mutableStateOf<StringResource?>(null) }
    ProvideNumberKeypad(settings.numberSeparators()) { keypad ->
        TandemChoiceDialog(visible = currency != null, onDismissRequest = onDismiss) {
            SheetCard(
                header = {
                    TandemModalHeader(
                        stringResource(Res.string.currency_rate_title, currency.orEmpty(), budgetCurrency),
                        onClose = onDismiss,
                    )
                },
                actions = {
                    NumberKeypadSlot()
                    TandemActionButton(
                        stringResource(Res.string.currency_save_rate),
                        TandemActionButtonTone.PRIMARY,
                        Modifier.fillMaxWidth(),
                    ) {
                        if (!keypad.commit()) return@TandemActionButton
                        val typed = typedRate(rate)
                        error = rateError(typed, date)
                        if (error == null && typed != null && currency != null) {
                            onSave(ExchangeRate(currency, budgetCurrency, typed, date.trim()), false)
                        }
                    }
                    if (existing != null && currency != null) {
                        RemoveRateButton(currency, existing) { onSave(existing, true) }
                    }
                },
            ) {
                Text(
                    stringResource(Res.string.exchange_rate_explainer, budgetCurrency, currency.orEmpty()),
                    color = tandemPalette.muted,
                    fontSize = TandemTypography.compactBody,
                )
                FormNumberField(
                    "rate",
                    stringResource(Res.string.exchange_rate_field, currency.orEmpty(), budgetCurrency),
                    decimalSpec(RATE_FRACTION_DIGITS, RATE_INTEGER_DIGITS),
                    rate.ifEmpty { null },
                    { rate = it.orEmpty() },
                    placeholder = "1.08",
                )
                DateField(
                    stringResource(Res.string.exchange_rate_as_of),
                    date.ifBlank { null },
                    stringResource(Res.string.exchange_rate_choose_date),
                ) { date = it.orEmpty() }
                if (history.size > 1) EarlierRates(history, budgetCurrency)
                error?.let { InlineMessage(stringResource(it), InlineMessageKind.ERROR) }
            }
        }
    }
}

@Composable
private fun RemoveRateButton(
    currency: String,
    existing: ExchangeRate,
    onRemove: () -> Unit,
) {
    ConfirmedDestructiveButton(
        stringResource(Res.string.exchange_rate_remove_confirm),
        DestructiveConfirmation(
            stringResource(Res.string.exchange_rate_remove_title),
            stringResource(Res.string.exchange_rate_remove_message, currency, formatLiveDate(existing.asOf)),
            stringResource(Res.string.exchange_rate_remove_confirm),
            stringResource(Res.string.exchange_rate_remove_dismiss),
        ),
        Modifier.fillMaxWidth(),
        onConfirm = onRemove,
    )
}

private fun rateError(
    typed: String?,
    date: String,
): StringResource? {
    val parsed = typed?.toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }
    return when {
        parsed == null -> Res.string.currency_rate_invalid
        !ISO_DATE.matches(date.trim()) -> Res.string.currency_date_invalid
        else -> null
    }
}

@Composable
private fun EarlierRates(
    history: List<ExchangeRate>,
    budgetCurrency: String,
) {
    val rows =
        history.dropLast(1).takeLast(5).asReversed().mapNotNull { rate ->
            rate.value?.let {
                stringResource(
                    Res.string.exchange_rate_earlier_row,
                    formatRate(it),
                    budgetCurrency,
                    formatLiveDate(rate.asOf),
                )
            }
        }
    Text(
        (listOf(stringResource(Res.string.exchange_rate_earlier)) + rows).joinToString("\n"),
        color = tandemPalette.muted,
        fontSize = TandemTypography.compactBody,
    )
}
