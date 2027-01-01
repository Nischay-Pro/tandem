package app.tandemforactual.ui.core.session

import app.tandemforactual.data.database.closeDatabase
import app.tandemforactual.ui.core.session.planning.PinnedPlanningDatabase
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

/**
 * Writes the extras of a budget just restored as encrypted into a new vault for it, which unlocking it then opens. The
 * vault is kept only once they are in it; returns how many, or 0 when none could be written.
 */
internal suspend fun TandemMobileSession.restoreIntoNewVault(
    budgetId: String,
    password: String,
    records: List<Triple<String, String, JsonObject>>,
    photoFiles: Map<String, String>,
    saved: (Int) -> Unit,
): Int {
    val vault = budgetVault ?: return 0
    if (password.isEmpty() || vault.hasStore(budgetId)) return 0
    val pending = withContext(NonCancellable) { vault.create(budgetId, password) }
    var kept = false
    try {
        val count =
            withContext(PinnedPlanningDatabase(budgetId, pending.database)) { planning.restore(budgetId, records, photoFiles, saved) }
        if (count > 0) {
            pending.commit()
            kept = true
        }
        return count
    } finally {
        withContext(NonCancellable) {
            if (!kept) expectedResult { pending.discard() }
            // Committing holds the new vault's key, which nothing needs until the budget is unlocked.
            if (kept && boundEncryptedBudgetId != budgetId) vault.forgetKey(budgetId)
            expectedResult { pending.database.closeDatabase() }
        }
    }
}
