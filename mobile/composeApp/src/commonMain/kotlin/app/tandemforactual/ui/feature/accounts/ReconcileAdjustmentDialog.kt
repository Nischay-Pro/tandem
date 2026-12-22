@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.data.actual.forCurrency
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.BodyText
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_cancel
import app.tandemforactual.ui.generated.resources.accounts_reconcile_adjustment_confirm
import app.tandemforactual.ui.generated.resources.accounts_reconcile_adjustment_message
import app.tandemforactual.ui.generated.resources.accounts_reconcile_adjustment_note
import app.tandemforactual.ui.generated.resources.accounts_reconcile_adjustment_title
import org.jetbrains.compose.resources.stringResource

/** An amount with every decimal it has, even when the budget hides them, since it is confirmed to the cent. */
private fun AppState.exactAccountMoney(
    minorUnits: Long,
    currency: String?,
): String {
    val settings = if (currency == null) budgetDisplaySettings else budgetDisplaySettings.forCurrency(currency)
    val decimals = if (minorUnits % HUNDREDTHS_PER_UNIT == 0L) 0 else STORED_AMOUNT_DIGITS
    return formatCurrency(
        minorUnits,
        settings?.copy(hideFraction = false, currencyFractionDigits = maxOf(settings.currencyFractionDigits, decimals)),
    )
}

/** The cleared balance, what it needs and the statement balance, in Actual's order, then what will be added. */
@Composable
private fun reconcileAdjustmentMessage(
    state: AppState,
    currency: String?,
    statementMinor: Long,
    differenceMinor: Long,
): String =
    stringResource(
        Res.string.accounts_reconcile_adjustment_message,
        state.exactAccountMoney(statementMinor - differenceMinor, currency),
        (if (differenceMinor > 0) "+" else "") + state.exactAccountMoney(differenceMinor, currency),
        state.exactAccountMoney(statementMinor, currency),
        stringResource(Res.string.accounts_reconcile_adjustment_note),
    )

/** Asks about the difference while [asking]; the first confirming tap closes it, so a second one adds nothing. */
@Composable
internal fun ReconcileAdjustmentQuestion(
    state: AppState,
    currency: String?,
    statementMinor: Long?,
    differenceMinor: Long?,
    asking: MutableState<Boolean>,
    onConfirm: (differenceMinor: Long) -> Unit,
) {
    if (statementMinor == null || differenceMinor == null) return
    var open by asking
    LaunchedEffect(differenceMinor) { if (differenceMinor == 0L) open = false }
    ReconcileAdjustmentDialog(
        visible = open && differenceMinor != 0L,
        message = reconcileAdjustmentMessage(state, currency, statementMinor, differenceMinor),
        onDismissRequest = { open = false },
    ) {
        if (open) {
            open = false
            onConfirm(differenceMinor)
        }
    }
}

/** Shows the exact difference before it is added as a transaction; nothing is created until it is confirmed. */
@Composable
private fun ReconcileAdjustmentDialog(
    visible: Boolean,
    message: String,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
) {
    TandemChoiceDialog(visible, onDismissRequest) {
        SheetCard(
            spacing = TandemSpacing.small,
            header = {
                TandemModalHeader(
                    title = stringResource(Res.string.accounts_reconcile_adjustment_title),
                    titleSize = TandemTypography.cardTitle,
                    onClose = onDismissRequest,
                )
            },
            actions = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TandemActionButton(
                        stringResource(Res.string.accounts_cancel),
                        TandemActionButtonTone.NEUTRAL,
                        Modifier.weight(1f),
                        onClick = onDismissRequest,
                    )
                    TandemActionButton(
                        stringResource(Res.string.accounts_reconcile_adjustment_confirm),
                        TandemActionButtonTone.PRIMARY,
                        Modifier.weight(1f),
                        onClick = onConfirm,
                    )
                }
            },
        ) {
            BodyText(message)
        }
    }
}
