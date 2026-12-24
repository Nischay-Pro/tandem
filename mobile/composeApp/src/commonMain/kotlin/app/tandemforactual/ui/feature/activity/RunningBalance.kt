package app.tandemforactual.ui.feature.activity

import app.tandemforactual.ui.core.search.ActivitySearchRecord
import app.tandemforactual.ui.core.state.LiveAccountSummary

/** The balance the account's register ends on: the one its page shows, counting every change waiting to sync; none until read. */
internal fun registerBalanceNow(
    accounts: List<LiveAccountSummary>,
    accountId: String,
): Long? = accounts.firstOrNull { it.id == accountId }?.takeIf { it.balanceOnDevice }?.balanceMinor

/**
 * The account's balance after each transaction, from its [balance] across every date, as Actual shows it, and its
 * amounts listed newest first.
 */
internal fun runningBalances(
    amountsNewestFirst: List<Long>,
    balance: Long,
): List<Long> = amountsNewestFirst.runningFold(balance) { after, amount -> after - amount }.dropLast(1)

/**
 * What each listed row takes off the balance. A split's lines are listed in place of the split, but Actual counts the
 * account's balance by the split's own total, so the split's total comes off once, at its last listed line.
 */
internal fun registerSteps(
    rows: List<ActivitySearchRecord>,
    all: List<ActivitySearchRecord>,
): List<Long> {
    val splitOfPart = all.filter { it.splitPartIds != null }.flatMap { split -> split.splitPartIds.orEmpty().map { it to split } }.toMap()
    val splits = rows.map { row -> row.recordId?.let(splitOfPart::get) }
    val lastLine = splits.withIndex().filter { it.value != null }.associate { it.value?.recordId to it.index }
    return rows.mapIndexed { index, row ->
        val split = splits[index]
        when {
            split == null -> row.amountMinorUnits
            lastLine[split.recordId] == index -> split.amountMinorUnits
            else -> 0L
        }
    }
}
