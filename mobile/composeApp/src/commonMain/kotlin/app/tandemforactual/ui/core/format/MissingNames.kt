package app.tandemforactual.ui.core.format

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.transaction_no_account
import app.tandemforactual.ui.generated.resources.transaction_no_payee
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** What a transaction row shows for a payee or account it doesn't have. */
internal data class MissingNames(
    val payee: String,
    val account: String,
)

@Composable
internal fun missingNames(): MissingNames =
    MissingNames(
        payee = stringResource(Res.string.transaction_no_payee),
        account = stringResource(Res.string.transaction_no_account),
    )

internal suspend fun loadMissingNames(): MissingNames =
    MissingNames(
        payee = getString(Res.string.transaction_no_payee),
        account = getString(Res.string.transaction_no_account),
    )
