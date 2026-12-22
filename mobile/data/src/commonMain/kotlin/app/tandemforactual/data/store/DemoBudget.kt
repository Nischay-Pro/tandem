package app.tandemforactual.data.store

/** IDs of the built-in sample budget start with this; it lives only on this device and never syncs. */
const val DEMO_BUDGET_PREFIX = "demo-"

fun isDemoBudgetId(budgetId: String?): Boolean = budgetId?.startsWith(DEMO_BUDGET_PREFIX) == true

/**
 * The open budget that background work, widgets, watches and other apps may use: never the sample budget, nor one kept
 * under another sign-in.
 */
fun sharedBudgetId(preferences: Map<String, String>): String? =
    preferences["selectedBudgetId"]?.takeIf { it.isNotBlank() && !isDemoBudgetId(it) && !ownedByAnotherServer(preferences, it) }
