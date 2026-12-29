package app.tandemforactual.data.store

import app.tandemforactual.data.database.TandemDatabase

/** Why nothing may change the budget from this device. */
enum class ReadOnlyReason {
    SAMPLE_BUDGET,
    ACTUAL_UNSUPPORTED,
    LOCKED,

    /** The budget came from another server than the one this device is signed in to. */
    OTHER_SERVER,
}

class BudgetReadOnlyException(
    val reason: ReadOnlyReason,
) : IllegalStateException("The budget is read-only on this device")

/** The one source of read-only mode. It is read at every write, so a lock turned on anywhere applies at once. */
fun interface WriteLock {
    suspend fun reason(): ReadOnlyReason?
}

/** A lock that also knows which server each budget on this device came from. */
interface BudgetServerLock {
    /** [ReadOnlyReason.OTHER_SERVER] when [budgetId] came from another server than the signed-in one. */
    suspend fun serverReason(budgetId: String): ReadOnlyReason?

    /** Ties [budgetId] to the signed-in server unless it has one; false when it came from another server. */
    suspend fun claim(budgetId: String): Boolean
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
        isDemoBudgetId(preferences[SELECTED_BUDGET_PREFERENCE]) -> ReadOnlyReason.SAMPLE_BUDGET
        ownedByAnotherServer(preferences, preferences[SELECTED_BUDGET_PREFERENCE]) -> ReadOnlyReason.OTHER_SERVER
        preferences["actualUnsupported"] == "true" -> ReadOnlyReason.ACTUAL_UNSUPPORTED
        preferences["readOnlyMode"] == "true" -> ReadOnlyReason.LOCKED
        else -> null
    }

/** Read-only from saved settings for [budgetId], which may not be the selected budget. */
fun readOnlyReason(
    preferences: Map<String, String?>,
    budgetId: String,
): ReadOnlyReason? =
    when {
        isDemoBudgetId(budgetId) -> ReadOnlyReason.SAMPLE_BUDGET
        ownedByAnotherServer(preferences, budgetId) -> ReadOnlyReason.OTHER_SERVER
        else -> readOnlyReason(preferences)
    }

/** Reads the lock from the settings saved in [database], the main database whatever budget is open. */
class PreferenceWriteLock(
    private val database: TandemDatabase,
) : WriteLock,
    BudgetServerLock {
    private val preferences = AppPreferencesStore(database)

    override suspend fun reason(): ReadOnlyReason? = readOnlyReason(preferences.read())

    override suspend fun serverReason(budgetId: String): ReadOnlyReason? =
        ReadOnlyReason.OTHER_SERVER.takeIf { ownedByAnotherServer(preferences.read(), budgetId) }

    override suspend fun claim(budgetId: String): Boolean {
        val saved = preferences.read()
        if (ownedByAnotherServer(saved, budgetId)) return false
        preferences.claimBudgets(saved[AppPreferencesStore.ACTIVE_SERVER_KEY].orEmpty(), listOf(budgetId))
        return true
    }
}

/** Why [budgetId] can't be synced or changed because it came from another server, or null. */
suspend fun WriteLock.serverReasonFor(budgetId: String): ReadOnlyReason? = (this as? BudgetServerLock)?.serverReason(budgetId)

/** Ties [budgetId] to the signed-in server before it syncs; false when it came from another server. */
suspend fun WriteLock.claimForSync(budgetId: String): Boolean = (this as? BudgetServerLock)?.claim(budgetId) ?: true

/** The sample budget never changes; any other budget follows the lock. */
suspend fun WriteLock.reasonFor(budgetId: String): ReadOnlyReason? =
    if (isDemoBudgetId(budgetId)) ReadOnlyReason.SAMPLE_BUDGET else serverReasonFor(budgetId) ?: reason()

suspend fun WriteLock.isLocked(): Boolean = reason() != null

suspend fun WriteLock.requireWritable() {
    reason()?.let { throw BudgetReadOnlyException(it) }
}

suspend fun WriteLock.requireWritable(budgetId: String) {
    reasonFor(budgetId)?.let { throw BudgetReadOnlyException(it) }
}
