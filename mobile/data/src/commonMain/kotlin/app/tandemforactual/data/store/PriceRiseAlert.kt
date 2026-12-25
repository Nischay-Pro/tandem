package app.tandemforactual.data.store

import app.tandemforactual.data.planning.Cadence
import app.tandemforactual.data.planning.RecurringCharge
import app.tandemforactual.data.planning.RecurringCharges

/**
 * Subscriptions whose price went up, announced once per rise. The first check only notes the rises already showing,
 * so turning this on doesn't announce old ones.
 */
suspend fun priceRiseAlert(
    repository: LocalBudgetRepository,
    preferences: AppPreferencesStore,
    budgetId: String,
    today: String,
    policy: NotificationPolicy,
    formatAmount: (Long) -> String,
): LocalAlert? {
    val risen =
        RecurringCharges
            .findInRows(repository.readChargeRows(budgetId), today)
            .filter { !it.stopped && it.priceRise != null }
    val key = "internal:announced-price-rises:$budgetId"
    val announced = preferences.announcedIds(key)
    preferences.putValue(key, risen.joinToString(",") { it.riseKey })
    val fresh = announced?.let { seen -> risen.filterNot { it.riseKey in seen } }.orEmpty()
    val first = fresh.firstOrNull() ?: return null
    val name = repository.findRecord(budgetId, "payee", first.payeeId)?.displayName ?: "A subscription"
    val message = priceRiseMessage(policy.shownName(name), first, fresh.size, policy, formatAmount)
    return LocalAlert(AlertKind.PRICE_RISE, "Subscription price went up", message)
}

private val RecurringCharge.riseKey: String get() = "$payeeId@${priceRise?.date}"

internal fun priceRiseMessage(
    name: String,
    charge: RecurringCharge,
    count: Int,
    policy: NotificationPolicy,
    formatAmount: (Long) -> String,
): String {
    val rise = charge.priceRise!!
    return when {
        count > 1 -> "$count subscriptions cost more now."
        policy.hideAmounts -> "$name costs ${rise.percent}% more now."
        else -> "$name now costs ${formatAmount(rise.toMinor)} ${per(charge.cadence)}, up ${formatAmount(rise.toMinor - rise.fromMinor)}."
    }
}

private fun per(cadence: Cadence): String =
    when (cadence) {
        Cadence.WEEKLY -> "a week"
        Cadence.MONTHLY -> "a month"
        Cadence.QUARTERLY -> "a quarter"
        Cadence.YEARLY -> "a year"
    }
