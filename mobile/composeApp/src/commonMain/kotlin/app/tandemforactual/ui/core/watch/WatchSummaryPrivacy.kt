package app.tandemforactual.ui.core.watch

import app.tandemforactual.data.store.DueSchedule
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.PRIVACY_MASK_NAMES_KEY
import app.tandemforactual.ui.core.PRIVACY_MODE_ENABLED_KEY
import app.tandemforactual.watch.WatchBill
import app.tandemforactual.watch.WatchSummary

/** [this] as Privacy Mode allows: no amounts, and no account, category, payee or schedule names when those are hidden too. */
internal fun WatchSummary.forPrivacy(preferences: Map<String, String>): WatchSummary {
    if (preferences[PRIVACY_MODE_ENABLED_KEY]?.toBooleanStrictOrNull() != true) return this
    val hidden = withoutAmounts()
    return if (preferences[PRIVACY_MASK_NAMES_KEY]?.toBooleanStrictOrNull() == true) hidden.withoutNames() else hidden
}

/** [this] with every name but the budget's masked, and no payees, which a quick add would send back as text. */
fun WatchSummary.withoutNames(): WatchSummary =
    copy(
        namesHidden = true,
        categories = categories.map { it.copy(name = MASKED_NAME) },
        quickCategories = quickCategories.map { it.copy(name = MASKED_NAME) },
        recentPayees = emptyList(),
        accountName = accountName?.let { MASKED_NAME },
        bills = bills.map { it.copy(name = MASKED_NAME) },
    )

internal fun DueSchedule.toWatch(): WatchBill =
    rangeMinor?.let { (low, high) -> WatchBill(name, date, low, high, approximate) }
        ?: WatchBill(name, date, amountMinor, null, approximate)
