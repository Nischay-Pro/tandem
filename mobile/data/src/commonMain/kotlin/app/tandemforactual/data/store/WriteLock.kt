package app.tandemforactual.data.store

import app.tandemforactual.data.database.TandemDatabase

/** Why nothing may change the budget from this device. */
enum class ReadOnlyReason {
    SAMPLE_BUDGET,
    ACTUAL_UNSUPPORTED,
    LOCKED,
}

class BudgetReadOnlyException(
    val reason: ReadOnlyReason,
) : IllegalStateException("The budget is read-only on this device")

/** The one source of read-only mode. It is read at every write, so a lock turned on anywhere applies at once. */
fun interface WriteLock {
    suspend fun reason(): ReadOnlyReason?
}

object UnlockedWriteLock : WriteLock {
    override suspend fun reason(): ReadOnlyReason? = null
}

/** For a store opened only to read, such as for a backup or a reminder. */
object ReadingOnly : WriteLock {
    override suspend fun reason(): ReadOnlyReason = ReadOnlyReason.LOCKED
}

/** Read-only from saved settings: the sample budget, an Actual release Tandem no longer supports, or "Lock editing". */
fun readOnlyReason(preferences: Map<String, String?>): ReadOnlyReason? =
    when {
        isDemoBudgetId(preferences["selectedBudgetId"]) -> ReadOnlyReason.SAMPLE_BUDGET
        preferences["actualUnsupported"] == "true" -> ReadOnlyReason.ACTUAL_UNSUPPORTED
        preferences["readOnlyMode"] == "true" -> ReadOnlyReason.LOCKED
        else -> null
    }

/** Reads the lock from the settings saved in [database], the main database whatever budget is open. */
class PreferenceWriteLock(
    private val database: TandemDatabase,
) : WriteLock {
    override suspend fun reason(): ReadOnlyReason? = readOnlyReason(database.appPreferenceDao().readAll().associate { it.name to it.value })
}

/** The sample budget never changes; any other budget follows the lock. */
suspend fun WriteLock.reasonFor(budgetId: String): ReadOnlyReason? =
    if (isDemoBudgetId(budgetId)) ReadOnlyReason.SAMPLE_BUDGET else reason()

suspend fun WriteLock.isLocked(): Boolean = reason() != null

suspend fun WriteLock.requireWritable() {
    reason()?.let { throw BudgetReadOnlyException(it) }
}

suspend fun WriteLock.requireWritable(budgetId: String) {
    reasonFor(budgetId)?.let { throw BudgetReadOnlyException(it) }
}
