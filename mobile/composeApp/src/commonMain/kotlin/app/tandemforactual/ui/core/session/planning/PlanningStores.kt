package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.PlanningSync
import app.tandemforactual.data.planning.PlanningTransport
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.data.store.reasonFor
import app.tandemforactual.ui.core.session.PlanningKeyring
import kotlinx.serialization.json.JsonObject

/** The open budget's planning records, sealed with its key from the keyring. */
internal interface PlanningStoreAccess {
    var keyring: PlanningKeyring

    val hasDatabase: Boolean

    fun planningStore(budgetId: String): PlanningStore?

    /** The store for a change, or null after saying why when the budget is read-only. */
    suspend fun writableStore(budgetId: String): PlanningStore?

    fun planningSync(
        budgetId: String,
        transport: PlanningTransport,
    ): PlanningSync

    /** Every planning and profile record in the budget, or null when its planning store isn't open. */
    suspend fun backupRecords(budgetId: String): List<Triple<String, String, JsonObject>>?

    /** Writes every planning record back from a backup; records already on the device with the same id are replaced. */
    suspend fun restore(
        budgetId: String,
        records: List<Triple<String, String, JsonObject>>,
    ): Int
}

internal class PlanningStores(
    private val database: () -> TandemDatabase?,
    private val writeLock: WriteLock,
    private val nowEpochMillis: () -> Long,
    private val onReadOnly: (ReadOnlyReason) -> Unit,
) : PlanningStoreAccess {
    override var keyring = PlanningKeyring(null)

    override val hasDatabase: Boolean get() = database() != null

    override fun planningStore(budgetId: String): PlanningStore? =
        database()?.let {
            PlanningStore(
                it.planningRecordDao(),
                budgetId,
                { keyring.cipherFor(budgetId) },
                writeLock = writeLock,
                now = nowEpochMillis,
            )
        }

    override suspend fun writableStore(budgetId: String): PlanningStore? {
        writeLock.reasonFor(budgetId)?.let {
            onReadOnly(it)
            return null
        }
        return planningStore(budgetId)
    }

    override fun planningSync(
        budgetId: String,
        transport: PlanningTransport,
    ) = PlanningSync(checkNotNull(database()).planningRecordDao(), budgetId, transport, writeLock = writeLock, now = nowEpochMillis)

    override suspend fun backupRecords(budgetId: String): List<Triple<String, String, JsonObject>>? =
        planningStore(budgetId)?.backupRecords()

    override suspend fun restore(
        budgetId: String,
        records: List<Triple<String, String, JsonObject>>,
    ): Int {
        val store = writableStore(budgetId) ?: return 0
        records.forEach { (id, type, body) -> store.put(id, type, body) }
        return records.size
    }
}
