package app.tandemforactual.data.store

import app.tandemforactual.data.actual.ActualDates

/** The schedules in [due] not yet announced under [key]; remembers [due] as announced. */
suspend fun unannouncedSchedules(
    preferences: AppPreferencesStore,
    key: String,
    due: List<DueSchedule>,
): List<DueSchedule> {
    val fresh = notYetAnnounced(preferences, key, due)
    preferences.putValue(key, due.joinToString(",") { it.key })
    return fresh
}

private suspend fun notYetAnnounced(
    preferences: AppPreferencesStore,
    key: String,
    due: List<DueSchedule>,
): List<DueSchedule> {
    val announced = preferences.announcedIds(key).orEmpty()
    return due.filterNot { it.key in announced }
}

/**
 * Schedules due from today through [NotificationPolicy.billLeadDays] days ahead that haven't been announced for that
 * date yet. A skipped or moved schedule announces again for its new date.
 */
suspend fun upcomingBillsAlert(
    repository: LocalBudgetRepository,
    preferences: AppPreferencesStore,
    budgetId: String,
    today: String,
    policy: NotificationPolicy,
    formatAmount: (Long) -> String,
): LocalAlert? = checkUpcomingBills(repository, preferences, budgetId, today, policy, formatAmount).record(preferences)

/** [upcomingBillsAlert] without saving anything yet, so a caller can stop it while it reads. */
suspend fun checkUpcomingBills(
    repository: LocalBudgetRepository,
    preferences: AppPreferencesStore,
    budgetId: String,
    today: String,
    policy: NotificationPolicy,
    formatAmount: (Long) -> String,
): CheckedAlert {
    val due = dueBills(repository, budgetId, today, ActualDates.addDays(today, policy.billLeadDays))
    val key = "internal:announced-bills:$budgetId"
    val fresh = notYetAnnounced(preferences, key, due)
    val alert = if (fresh.isEmpty()) null else billsAlert(fresh, today, policy, formatAmount)
    return CheckedAlert(alert, key, due.joinToString(",") { it.key })
}

private fun billsAlert(
    fresh: List<DueSchedule>,
    today: String,
    policy: NotificationPolicy,
    formatAmount: (Long) -> String,
): LocalAlert {
    val dueToday = fresh.all { it.date == today }
    val message =
        if (fresh.size == 1) {
            val only = fresh.single()
            val money =
                only.amountMinor
                    ?.takeUnless { policy.hideAmounts }
                    ?.let { " for ${formatAmount(kotlin.math.abs(it))}" }
                    .orEmpty()
            "${policy.shownName(only.name)} is due ${if (dueToday) "today" else "soon"}$money."
        } else {
            "${policy.shownName(fresh[0].name)} and ${fresh.size - 1} more are due ${dueWhen(dueToday, policy.billLeadDays)}."
        }
    return LocalAlert(
        AlertKind.UPCOMING_BILLS,
        "Upcoming schedules",
        message,
        urgent =
            policy.timeSensitiveBills && fresh.any { it.date == today },
        dueToday = dueToday,
    )
}

private fun dueWhen(
    today: Boolean,
    leadDays: Int,
): String =
    when {
        today -> "today"
        leadDays == 1 -> "by tomorrow"
        else -> "in the next $leadDays days"
    }
