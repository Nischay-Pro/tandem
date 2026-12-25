package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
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
