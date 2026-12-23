package app.tandemforactual.ui.core.format

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_deleted_account
import app.tandemforactual.ui.generated.resources.reports_deleted_category
import app.tandemforactual.ui.generated.resources.reports_deleted_payee
import app.tandemforactual.ui.generated.resources.transaction_no_account
import app.tandemforactual.ui.generated.resources.transaction_no_payee
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** What a transaction row shows for a payee or account it doesn't have. */
internal data class MissingNames(
    val payee: String,
    val account: String,
    val deletedPayee: String,
    val deletedAccount: String,
    val deletedCategory: String,
)

@Composable
internal fun missingNames(): MissingNames =
    MissingNames(
        payee = stringResource(Res.string.transaction_no_payee),
        account = stringResource(Res.string.transaction_no_account),
        deletedPayee = stringResource(Res.string.reports_deleted_payee),
        deletedAccount = stringResource(Res.string.reports_deleted_account),
        deletedCategory = stringResource(Res.string.reports_deleted_category),
    )

internal suspend fun loadMissingNames(): MissingNames =
    MissingNames(
        payee = getString(Res.string.transaction_no_payee),
        account = getString(Res.string.transaction_no_account),
        deletedPayee = getString(Res.string.reports_deleted_payee),
        deletedAccount = getString(Res.string.reports_deleted_account),
        deletedCategory = getString(Res.string.reports_deleted_category),
    )
