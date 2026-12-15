package app.tandemforactual.data.counting

/**
 * The "What counts in totals" choices. The defaults are Actual's: every account in net worth, categorized transfers to
 * off-budget accounts (contributions, loan payments) as spending, and hidden categories in spending.
 */
data class CountingOptions(
    val retirementInNetWorth: Boolean = true,
    val cryptoInNetWorth: Boolean = true,
    val investmentsInNetWorth: Boolean = true,
    val debtsInNetWorth: Boolean = true,
    val offBudgetTransfersAsSpending: Boolean = true,
    val hiddenCategoriesInSpending: Boolean = true,
) {
    internal fun inNetWorth(accountClass: AccountClass): Boolean =
        when (accountClass) {
            AccountClass.EVERYDAY -> true
            AccountClass.INVESTMENT -> investmentsInNetWorth
            AccountClass.RETIREMENT -> retirementInNetWorth
            AccountClass.CRYPTO -> cryptoInNetWorth
            AccountClass.DEBT -> debtsInNetWorth
        }
}
