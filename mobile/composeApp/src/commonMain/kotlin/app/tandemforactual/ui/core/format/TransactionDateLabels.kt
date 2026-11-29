package app.tandemforactual.ui.core.format

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transaction_date_today
import app.tandemforactual.ui.generated.resources.transaction_date_undated
import app.tandemforactual.ui.generated.resources.transaction_date_yesterday
import org.jetbrains.compose.resources.stringResource

internal data class TransactionDateLabels(
    val today: String,
    val yesterday: String,
    val undated: String,
)

internal val ENGLISH_TRANSACTION_DATE_LABELS =
    TransactionDateLabels(
        today = "Today",
        yesterday = "Yesterday",
        undated = "Undated",
    )

@Composable
internal fun transactionDateLabels(): TransactionDateLabels =
    TransactionDateLabels(
        today = stringResource(Res.string.transaction_date_today),
        yesterday = stringResource(Res.string.transaction_date_yesterday),
        undated = stringResource(Res.string.transaction_date_undated),
    )
