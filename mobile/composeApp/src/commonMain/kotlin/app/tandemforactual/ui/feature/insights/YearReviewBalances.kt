package app.tandemforactual.ui.feature.insights

import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.data.counting.CountedAccount
import app.tandemforactual.data.counting.CountedBalances
import app.tandemforactual.data.counting.CountedNetWorth
import app.tandemforactual.data.counting.Counting
import app.tandemforactual.ui.core.state.AppCounting

/** A Tandem account class's signed ledger movement during the selected year. */
internal data class YearReviewAccountClassChange(
    val accountClass: AccountClass,
    val changeMinor: Long,
)

/**
 * How the credit cards moved during the selected year, apart from any classed as debt: their signed balances, and what was
 * owed on them, which leaves out balances in credit.
 */
internal data class YearReviewCardChange(
    val balanceChangeMinor: Long,
    val owedChangeMinor: Long,
)

/** The change between the first and last point, or null when a rate is missing. */
internal fun List<CountedNetWorth>.yearChange(): Long? =
    takeIf { it.size >= 2 && it.all { point -> point.missingRates.isEmpty() } }
        ?.let { it.last().netMinor - it.first().netMinor }

/** What an account already held when it was added isn't a change during the year, so it counts from the opening day. */
internal fun AppCounting.addedBalancesAsOpening(
    openingDate: String,
    endDate: String,
): AppCounting =
    copy(
        book =
            book.copy(
                transactions =
                    book.transactions.map {
                        if (it.startingBalance && it.date > openingDate && it.date <= endDate) it.copy(date = openingDate) else it
                    },
            ),
    )

internal fun AppCounting.accountClassChanges(
    openingDate: String,
    endDate: String,
    today: String,
): List<YearReviewAccountClassChange> {
    val openingBalances = Counting.balancesThrough(book, openingDate, today, currency, options)
    val closingBalances = Counting.balancesThrough(book, endDate, today, currency, options)
    return listOf(AccountClass.INVESTMENT, AccountClass.RETIREMENT, AccountClass.CRYPTO, AccountClass.DEBT)
        .mapNotNull { accountClass ->
            if (!isCountedInNetWorth(accountClass)) return@mapNotNull null
            val classAccounts = book.accounts.values.filter { it.accountClass == accountClass }
            val openingIds = classAccounts.filter { openingDate < today || !it.closed }.map { it.id }
            val closingIds = classAccounts.filter { endDate < today || !it.closed }.map { it.id }
            val opening = Counting.accountsTotal(book, openingBalances, openingIds, openingDate, currency)
            val closing = Counting.accountsTotal(book, closingBalances, closingIds, endDate, currency)
            val change = closing.totalMinor - opening.totalMinor
            // Accounts closed today drop out of the closing side, as in net worth; long-closed ones say nothing.
            val gone = closingIds.isEmpty() && change == 0L
            YearReviewAccountClassChange(accountClass, change).takeUnless { gone || !opening.complete || !closing.complete }
        }
}

/** Credit cards among the everyday accounts, by the same rules as the account classes. */
internal fun AppCounting.cardChange(
    cardIds: Set<String>,
    openingDate: String,
    endDate: String,
    today: String,
): YearReviewCardChange? {
    val cards = book.accounts.values.filter { it.id in cardIds && it.accountClass == AccountClass.EVERYDAY }

    fun totals(date: String): List<Long>? {
        val balances = Counting.balancesThrough(book, date, today, currency, options)
        val converted =
            cards
                .filter { date < today || !it.closed }
                .map { Counting.accountsTotal(book, balances, listOf(it.id), date, currency) }
        return converted.takeIf { all -> all.all { it.complete } }?.map { it.totalMinor }
    }

    val opening = totals(openingDate)
    val closing = totals(endDate)
    if (opening == null || closing == null) return null
    return YearReviewCardChange(
        balanceChangeMinor = closing.sum() - opening.sum(),
        owedChangeMinor = closing.sumOf(::owed) - opening.sumOf(::owed),
    )
}

private fun owed(balanceMinor: Long): Long = (-balanceMinor).coerceAtLeast(0L)

/** Net reduction in positive balances owed across tracked loan and mortgage accounts, in budget currency. */
internal fun AppCounting.debtBalanceReductionMinor(
    openingDate: String,
    endDate: String,
    today: String,
): Long? {
    val debtAccounts = book.accounts.values.filter { it.accountClass == AccountClass.DEBT }
    if (debtAccounts.isEmpty()) return null
    val openingDebt = owedOn(debtAccounts, openingDate, today)
    val closingDebt = owedOn(debtAccounts, endDate, today)
    if (openingDebt == null || closingDebt == null) return null
    return (openingDebt - closingDebt).takeIf { it > 0L }
}

/** Whether more was owed on [cardIds] at the end of the year than at its start, however each card is classed. */
internal fun AppCounting.cardDebtGrew(
    cardIds: Set<String>,
    openingDate: String,
    endDate: String,
    today: String,
): Boolean? {
    val cards = book.accounts.values.filter { it.id in cardIds }
    val opening = owedOn(cards, openingDate, today)
    val closing = owedOn(cards, endDate, today)
    if (opening == null || closing == null) return null
    return closing > opening
}

/** What was owed across [accounts] on [date], or null when a balance can't be converted exactly. */
private fun AppCounting.owedOn(
    accounts: List<CountedAccount>,
    date: String,
    today: String,
): Long? {
    val ids = accounts.filter { date < today || !it.closed }.map { it.id }.toSet()
    return debtTotal(ids, Counting.balancesThrough(book, date, today, currency, options), date)
}

/** What is owed across [accountIds] on [date], or null when a balance can't be converted exactly. */
private fun AppCounting.debtTotal(
    accountIds: Set<String>,
    balances: CountedBalances,
    date: String,
): Long? {
    val converted = accountIds.map { Counting.accountsTotal(book, balances, listOf(it), date, currency) }
    if (converted.any { !it.complete || it.approximate }) return null
    return converted.sumOf { (-it.totalMinor).coerceAtLeast(0L) }
}

private fun AppCounting.isCountedInNetWorth(accountClass: AccountClass): Boolean =
    when (accountClass) {
        AccountClass.EVERYDAY -> true
        AccountClass.INVESTMENT -> options.investmentsInNetWorth
        AccountClass.RETIREMENT -> options.retirementInNetWorth
        AccountClass.CRYPTO -> options.cryptoInNetWorth
        AccountClass.DEBT -> options.debtsInNetWorth
    }
