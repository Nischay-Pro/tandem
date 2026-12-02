package app.tandemforactual.ui.feature.activity

/**
 * The account's balance after each transaction, from its balance at the end of [today] and its dated amounts listed
 * newest first. Transactions dated after [today] aren't in that balance yet, so they are added on top.
 */
internal fun runningBalances(
    rowsNewestFirst: List<Pair<String, Long>>,
    balanceToday: Long,
    today: String,
): List<Long> {
    val newest = balanceToday + rowsNewestFirst.filter { (date, _) -> date > today }.sumOf { it.second }
    return rowsNewestFirst.runningFold(newest) { balance, (_, amount) -> balance - amount }.dropLast(1)
}
