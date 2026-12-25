package app.tandemforactual.ui.core.search

import app.tandemforactual.data.store.ActivityScanOrder
import app.tandemforactual.data.store.amountScanOrder
import app.tandemforactual.data.store.payeeScanOrder
import app.tandemforactual.ui.core.session.activity.ActivitySearchOrder

/** The order [sort] reads the database in, with the payee names it sorts by, as the in-memory sorts order the same rows. */
internal fun activitySearchOrder(
    sort: ActivitySortOrder,
    names: ActivitySearchNames,
): ActivitySearchOrder =
    when (sort) {
        ActivitySortOrder.NEWEST_FIRST -> ActivitySearchOrder(sort) { _, _ -> ActivityScanOrder(sort, older = true) }
        ActivitySortOrder.OLDEST_FIRST -> ActivitySearchOrder(sort) { _, _ -> ActivityScanOrder(sort, older = false) }
        ActivitySortOrder.AMOUNT_HIGH_TO_LOW -> amountOrder(sort, largestFirst = true)
        ActivitySortOrder.AMOUNT_LOW_TO_HIGH -> amountOrder(sort, largestFirst = false)
        ActivitySortOrder.PAYEE_A_TO_Z -> payeeOrder(sort, names)
    }

private fun amountOrder(
    sort: ActivitySortOrder,
    largestFirst: Boolean,
) = ActivitySearchOrder(sort) { repository, budgetId -> repository.amountScanOrder(budgetId, largestFirst) }

private fun payeeOrder(
    sort: ActivitySortOrder,
    names: ActivitySearchNames,
): ActivitySearchOrder {
    val labels = names.fallbacks
    return ActivitySearchOrder(listOf(sort, names.payees, labels.noPayee, labels.deletedPayee)) { _, _ ->
        payeeScanOrder(names.payees, labels.noPayee, labels.deletedPayee)
    }
}
