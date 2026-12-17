package app.tandemforactual.data.counting

import app.tandemforactual.data.planning.AccountKind

/** Where an account of this kind sits in net worth: loans and mortgages are debts, credit cards everyday money. */
val AccountKind.accountClass: AccountClass
    get() =
        when (this) {
            AccountKind.INVESTMENT -> AccountClass.INVESTMENT
            AccountKind.RETIREMENT -> AccountClass.RETIREMENT
            AccountKind.CRYPTO -> AccountClass.CRYPTO
            AccountKind.LOAN, AccountKind.MORTGAGE -> AccountClass.DEBT
            AccountKind.BANK, AccountKind.SAVINGS, AccountKind.CREDIT_CARD, AccountKind.CASH, AccountKind.OTHER -> AccountClass.EVERYDAY
        }
