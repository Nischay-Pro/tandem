package app.tandemforactual.ui.core.session

/** Whether this device has a copy of [budgetId] the current sign-in may open without downloading it. */
internal fun TandemMobileSession.hasBudget(budgetId: String): Boolean = cachedBudgets.any { it.budgetId == budgetId }
