@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.sheets.ConfirmationFigure
import app.tandemforactual.ui.design.sheets.FigureConfirmationDialog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_balance
import app.tandemforactual.ui.generated.resources.accounts_cancel
import app.tandemforactual.ui.generated.resources.accounts_holdings_adjust_confirm
import app.tandemforactual.ui.generated.resources.accounts_holdings_adjust_note
import app.tandemforactual.ui.generated.resources.accounts_holdings_adjust_title
import app.tandemforactual.ui.generated.resources.accounts_holdings_adjust_value
import org.jetbrains.compose.resources.stringResource

/** Asks before a balance adjustment is added to bring the balance to the holdings' value, with both and the difference as rows. */
@Composable
internal fun HoldingsAdjustmentDialog(
    visible: Boolean,
    state: AppState,
    currency: String?,
    balanceMinor: Long,
    adjustmentMinor: Long,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
) {
    FigureConfirmationDialog(
        visible = visible,
        title = stringResource(Res.string.accounts_holdings_adjust_title),
        figures =
            listOf(
                ConfirmationFigure(stringResource(Res.string.accounts_balance), state.exactAccountMoney(balanceMinor, currency)),
                ConfirmationFigure(
                    stringResource(Res.string.accounts_holdings_adjust_value),
                    state.exactAccountMoney(balanceMinor + adjustmentMinor, currency),
                ),
            ),
        result = adjustmentFigure(state, currency, adjustmentMinor),
        note = stringResource(Res.string.accounts_holdings_adjust_note),
        confirmLabel = stringResource(Res.string.accounts_holdings_adjust_confirm),
        dismissLabel = stringResource(Res.string.accounts_cancel),
        privacyMode = state.privacyModeEnabled,
        onDismissRequest = onDismissRequest,
        onConfirm = onConfirm,
    )
}
