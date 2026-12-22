@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.accounts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.tandemforactual.ui.core.format.formatAccountMoney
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

/** The difference with a plus when it adds money, as Actual writes it. */
private fun AppState.signedAccountMoney(
    minorUnits: Long,
    currency: String?,
): String = (if (minorUnits > 0) "+" else "") + formatAccountMoney(minorUnits, currency)

/** The cleared balance, what it needs and the statement balance, in Actual's order, then what will be added. */
@Composable
internal fun reconcileAdjustmentMessage(
    state: AppState,
    currency: String?,
    statementMinor: Long,
    differenceMinor: Long,
): String =
    stringResource(
        Res.string.accounts_reconcile_adjustment_message,
        state.formatAccountMoney(statementMinor - differenceMinor, currency),
        state.signedAccountMoney(differenceMinor, currency),
        state.formatAccountMoney(statementMinor, currency),
        stringResource(Res.string.accounts_reconcile_adjustment_note),
    )

/** Shows the exact difference before it is added as a transaction; nothing is created until it is confirmed. */
@Composable
internal fun ReconcileAdjustmentDialog(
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
