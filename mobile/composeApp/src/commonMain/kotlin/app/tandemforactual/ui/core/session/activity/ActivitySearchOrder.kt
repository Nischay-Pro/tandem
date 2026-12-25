package app.tandemforactual.ui.core.session.activity

import app.tandemforactual.data.store.ActivityScanOrder
import app.tandemforactual.data.store.LocalBudgetRepository

/** How a search is ordered, built over the budget when the search starts; two with the same [key] are the same order. */
internal class ActivitySearchOrder(
    val key: Any,
    val build: suspend (LocalBudgetRepository, String) -> ActivityScanOrder,
) {
    override fun equals(other: Any?): Boolean = other is ActivitySearchOrder && other.key == key

    override fun hashCode(): Int = key.hashCode()
}
