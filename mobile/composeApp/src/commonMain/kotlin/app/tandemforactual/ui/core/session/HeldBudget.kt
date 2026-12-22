package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BudgetCatalogItem

/** A budget kept here under another sign-in. [ownerUnknown] when nobody who can sign in is recorded for it, so the person may say it's theirs. */
internal data class HeldBudget(
    val budget: BudgetCatalogItem,
    val ownerUnknown: Boolean,
)
