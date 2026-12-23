package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.CACHED_BUDGET_CATALOG_KEY
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.decodeCachedBudgetCatalog
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_saved_budget

/** What the budgets [budgetIds] are called, as far as this device knows. */
internal suspend fun TandemMobileSession.budgetNames(budgetIds: Set<String>): Any {
    val remembered = decodeCachedBudgetCatalog(preferencesStore?.read()?.get(CACHED_BUDGET_CATALOG_KEY).orEmpty())
    val names = (cachedBudgets + remembered + budgets).associate { it.budgetId to it.name }
    val known = budgetIds.mapNotNull { names[it] }.distinct().sorted()
    return if (known.isEmpty()) uiText(Res.string.session_saved_budget) else known.joinToString(", ")
}
