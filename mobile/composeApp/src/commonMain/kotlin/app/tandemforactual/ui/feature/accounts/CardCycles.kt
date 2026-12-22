package app.tandemforactual.ui.feature.accounts

import app.tandemforactual.data.actual.ActualDates
import app.tandemforactual.ui.core.DAYS_PER_WEEK
import app.tandemforactual.ui.core.MONTH_LENGTH
import app.tandemforactual.ui.core.format.daysInMonth

/**
 * One closed card statement: the days it covers, when it's due, what was charged and paid in it, what was owed at
 * closing, and what was paid on it since.
 */
internal data class CardStatement(
    val openedOn: String,
    val closedOn: String,
    val dueOn: String?,
    val chargesMinor: Long,
    val paymentsMinor: Long,
    val owedMinor: Long,
    val paidSinceMinor: Long,
) {
    val paid: Boolean get() = owedMinor <= 0 || paidSinceMinor >= owedMinor
    val stillOwedMinor: Long get() = (owedMinor - paidSinceMinor).coerceAtLeast(0)
}

/** The cycle still open: the days it runs and what has been charged in it so far. */
internal data class CardCycle(
    val openedOn: String,
    val closesOn: String,
    val spentMinor: Long,
)

/** The day a statement closing on [closeDay] closes in [monthId], moved to the month's last day when it is shorter. */
internal fun statementCloseDate(
    monthId: String,
    closeDay: Int,
): String? {
    val days = daysInMonth(monthId) ?: return null
    return "$monthId-${closeDay.coerceAtMost(days).toString().padStart(2, '0')}"
}

/** The first [dueDay] after a statement closes on [closedOn]. */
internal fun statementDueDate(
    closedOn: String,
    dueDay: Int,
): String {
    val sameMonth = statementCloseDate(closedOn.take(MONTH_LENGTH), dueDay)
    return sameMonth?.takeIf { it > closedOn } ?: statementCloseDate(nextMonth(closedOn.take(MONTH_LENGTH)), dueDay).orEmpty()
}

internal fun daysBetween(
    from: String,
    to: String,
): Long = ActualDates.dayNumber(ActualDates.toInt(to)) - ActualDates.dayNumber(ActualDates.toInt(from))

private fun nextMonth(monthId: String): String = ActualDates.addDays("$monthId-$LAST_DAY_IN_EVERY_MONTH", DAYS_PER_WEEK).take(MONTH_LENGTH)

private fun monthBefore(monthId: String): String? {
    val year = monthId.substringBefore('-').toIntOrNull() ?: return null
    val month = monthId.substringAfter('-', "").toIntOrNull()?.takeIf { it in 1..12 } ?: return null
    return if (month == 1) "${year - 1}-12" else "$year-${(month - 1).toString().padStart(2, '0')}"
}

private fun closesUpTo(
    today: String,
    closeDay: Int,
    count: Int,
): List<String> =
    generateSequence(today.take(MONTH_LENGTH), ::monthBefore)
        .mapNotNull { statementCloseDate(it, closeDay) }
        .filter { it <= today }
        .take(count)
        .toList()

/**
 * The last [count] statements closed by [today], newest first, from the card's dated amounts (charges negative) and
 * its balance across every date, as Actual shows it. A statement's balance is that balance less everything dated after
 * it closed, future-dated payments included.
 */
internal fun cardStatements(
    transactions: List<Pair<String, Long>>,
    balanceMinor: Long,
    closeDay: Int,
    dueDay: Int?,
    today: String,
    count: Int,
): List<CardStatement> {
    val closes = closesUpTo(today, closeDay, count + 1)
    return closes.zipWithNext().take(count).mapIndexed { index, (closed, previous) ->
        val nextClose = closes.getOrNull(index - 1) ?: today
        val cycle = transactions.filter { (date, _) -> date > previous && date <= closed }
        val after = transactions.filter { (date, _) -> date > closed }
        val since = transactions.filter { (date, _) -> date > closed && date <= nextClose }
        CardStatement(
            openedOn = ActualDates.addDays(previous, 1),
            closedOn = closed,
            dueOn = dueDay?.let { statementDueDate(closed, it) },
            chargesMinor = -cycle.filter { it.second < 0 }.sumOf { it.second },
            paymentsMinor = cycle.filter { it.second > 0 }.sumOf { it.second },
            owedMinor = -(balanceMinor - after.sumOf { it.second }),
            paidSinceMinor = since.filter { it.second > 0 }.sumOf { it.second },
        )
    }
}

/** The cycle open on [today]: from the day after the last close to the next close, with its charges so far. */
internal fun currentCycle(
    transactions: List<Pair<String, Long>>,
    closeDay: Int,
    today: String,
): CardCycle? {
    val lastClose = closesUpTo(today, closeDay, 1).firstOrNull() ?: return null
    val thisMonth = statementCloseDate(today.take(MONTH_LENGTH), closeDay) ?: return null
    val closes = if (thisMonth > today) thisMonth else statementCloseDate(nextMonth(today.take(MONTH_LENGTH)), closeDay) ?: return null
    val spent = -transactions.filter { (date, amount) -> date > lastClose && date <= today && amount < 0 }.sumOf { it.second }
    return CardCycle(ActualDates.addDays(lastClose, 1), closes, spent)
}

/** The next payment to make: the latest statement while it's unpaid and not past due, otherwise the open cycle's. */
internal fun nextCardDue(
    latest: CardStatement?,
    cycle: CardCycle?,
    dueDay: Int?,
    today: String,
): String? {
    val owing = latest?.dueOn?.takeIf { !latest.paid && it >= today }
    return owing ?: dueDay?.let { day -> cycle?.closesOn?.let { statementDueDate(it, day) } }
}

private const val LAST_DAY_IN_EVERY_MONTH = 28
