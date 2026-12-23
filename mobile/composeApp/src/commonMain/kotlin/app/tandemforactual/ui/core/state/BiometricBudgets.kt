package app.tandemforactual.ui.core.state

import app.tandemforactual.ui.core.BIOMETRIC_BUDGETS_KEY
import app.tandemforactual.ui.core.BIOMETRIC_LOCK_ENABLED_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_ENCRYPTED_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_ID_KEY

/** Notes whether [budgetId] opens with biometrics, so its choice outlasts a saved password that stops working. */
internal fun AppState.chooseBiometrics(
    budgetId: String,
    on: Boolean,
) {
    biometricBudgetIds = if (on) biometricBudgetIds + budgetId else biometricBudgetIds - budgetId
}

internal fun encodeBiometricBudgets(budgetIds: Set<String>): String = budgetIds.sorted().joinToString(",")

/**
 * The encrypted budgets that open with biometrics. Before each budget had its own choice, one switch stood for the app lock
 * and the budget that was open, so without a saved choice it's taken from there.
 */
internal fun restoredBiometricBudgets(saved: Map<String, String>): Set<String> {
    val chosen = saved[BIOMETRIC_BUDGETS_KEY]
    val shared = saved[BIOMETRIC_LOCK_ENABLED_KEY] == "true" && saved[SELECTED_BUDGET_ENCRYPTED_KEY] == "true"
    return when {
        chosen != null -> chosen.split(",").filterTo(mutableSetOf(), String::isNotBlank)
        shared -> setOfNotNull(saved[SELECTED_BUDGET_ID_KEY]?.takeIf(String::isNotBlank))
        else -> emptySet()
    }
}
