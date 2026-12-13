package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.bankSyncSignFlips
import app.tandemforactual.data.planning.setBankSyncSignFlip
import app.tandemforactual.data.store.ReadingOnly
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.session.runCatchingExceptCancellation
import kotlinx.coroutines.flow.first

/** The accounts whose bank sync reverses each amount, from the budget's planning records; none when they can't be read. */
internal suspend fun PlanningController.bankSyncSignFlips(budgetId: String): Set<String> =
    runCatchingExceptCancellation { planningStore(budgetId)?.bankSyncSignFlips()?.first() }.getOrNull().orEmpty()

/** Saves whether the account's bank sync reverses amounts, for every Tandem device; read-only mode leaves it unchanged. */
internal suspend fun PlanningController.saveBankSyncSignFlip(
    budgetId: String,
    accountId: String,
    flip: Boolean,
) {
    writableStore(budgetId)?.setBankSyncSignFlip(accountId, flip)
}

/**
 * The same accounts for background sync, which has no session, from [planningDatabase]: the encrypted budget's own one, or
 * the main one; none until this device holds the planning key.
 */
object BankSyncSignFlips {
    suspend fun read(
        planningDatabase: TandemDatabase,
        planningKeys: DeviceCredentialStore?,
        budgetId: String,
    ): Set<String> {
        val key = PlanningKeyring(planningKeys).existingKey(budgetId) ?: return emptySet()
        return runCatchingExceptCancellation {
            PlanningStore(planningDatabase.planningRecordDao(), budgetId, PlanningCipher(key), writeLock = ReadingOnly) { 0L }
                .bankSyncSignFlips()
                .first()
        }.getOrDefault(emptySet())
    }
}
