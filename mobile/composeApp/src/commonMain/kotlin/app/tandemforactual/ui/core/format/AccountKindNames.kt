package app.tandemforactual.ui.core.format

import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_group_bank
import app.tandemforactual.ui.generated.resources.accounts_group_cash
import app.tandemforactual.ui.generated.resources.accounts_group_credit_card
import app.tandemforactual.ui.generated.resources.accounts_group_crypto
import app.tandemforactual.ui.generated.resources.accounts_group_investment
import app.tandemforactual.ui.generated.resources.accounts_group_loan
import app.tandemforactual.ui.generated.resources.accounts_group_mortgage
import app.tandemforactual.ui.generated.resources.accounts_group_other
import app.tandemforactual.ui.generated.resources.accounts_group_retirement
import app.tandemforactual.ui.generated.resources.accounts_group_savings
import org.jetbrains.compose.resources.StringResource

/** The heading of the account list group that holds this kind. */
internal val AccountKind.groupNameResource: StringResource
    get() =
        when (this) {
            AccountKind.BANK -> Res.string.accounts_group_bank
            AccountKind.SAVINGS -> Res.string.accounts_group_savings
            AccountKind.CREDIT_CARD -> Res.string.accounts_group_credit_card
            AccountKind.CASH -> Res.string.accounts_group_cash
            AccountKind.INVESTMENT -> Res.string.accounts_group_investment
            AccountKind.RETIREMENT -> Res.string.accounts_group_retirement
            AccountKind.CRYPTO -> Res.string.accounts_group_crypto
            AccountKind.LOAN -> Res.string.accounts_group_loan
            AccountKind.MORTGAGE -> Res.string.accounts_group_mortgage
            AccountKind.OTHER -> Res.string.accounts_group_other
        }
