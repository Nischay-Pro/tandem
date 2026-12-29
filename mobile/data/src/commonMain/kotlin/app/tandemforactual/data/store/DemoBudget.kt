package app.tandemforactual.data.store

/** The setting that holds the budget chosen on this device. */
const val SELECTED_BUDGET_PREFERENCE = "selectedBudgetId"

/** IDs of the built-in sample budget start with this; it lives only on this device and never syncs. */
const val DEMO_BUDGET_PREFIX = "demo-"

fun isDemoBudgetId(budgetId: String?): Boolean = budgetId?.startsWith(DEMO_BUDGET_PREFIX) == true

/**
 * The open budget that background work, widgets, watches and other apps may use: never the sample budget, nor one kept
 * under another sign-in.
 */
fun sharedBudgetId(preferences: Map<String, String>): String? =
    preferences[SELECTED_BUDGET_PREFERENCE]?.takeIf { it.isNotBlank() && !isDemoBudgetId(it) && !ownedByAnotherServer(preferences, it) }
