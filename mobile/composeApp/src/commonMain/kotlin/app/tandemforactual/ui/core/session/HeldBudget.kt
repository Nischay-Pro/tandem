package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BudgetCatalogItem

/** A budget kept here under another sign-in. [ownerUnknown] when nobody recorded whose, so the person may say it's theirs. */
internal data class HeldBudget(
    val budget: BudgetCatalogItem,
    val ownerUnknown: Boolean,
)
