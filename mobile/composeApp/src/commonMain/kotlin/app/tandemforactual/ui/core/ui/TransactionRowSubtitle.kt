package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transactions_type_transfer
import org.jetbrains.compose.resources.stringResource

/** The subtitle Activity gives [transaction], which names a transfer as one. */
@Composable
internal fun transactionRowSubtitle(
    transaction: TransactionItem,
    showAccount: Boolean = false,
    showDate: Boolean = false,
): String =
    activityTransactionSubtitle(
        transaction,
        showAccount,
        stringResource(Res.string.transactions_type_transfer),
        showDate,
        LocalMaskNames.current,
    )

/** [subtitle] as the row shows it: while names are hidden, masked but for the date it carries in place of a date heading. */
@Composable
@ReadOnlyComposable
internal fun maskedSubtitle(
    subtitle: String,
    transaction: TransactionItem,
    showDate: Boolean,
): String =
    if (LocalMaskNames.current) {
        listOfNotNull(transaction.dateLabel.takeIf { showDate && it.isNotBlank() }, MASKED_NAME).joinToString(" · ")
    } else {
        subtitle
    }
