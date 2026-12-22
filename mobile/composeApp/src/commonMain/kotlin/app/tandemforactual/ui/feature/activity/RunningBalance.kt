package app.tandemforactual.ui.feature.activity

/**
 * The account's balance after each transaction, from its [balance] across every date, as Actual shows it, and its
 * amounts listed newest first.
 */
internal fun runningBalances(
    amountsNewestFirst: List<Long>,
    balance: Long,
): List<Long> = amountsNewestFirst.runningFold(balance) { after, amount -> after - amount }.dropLast(1)
