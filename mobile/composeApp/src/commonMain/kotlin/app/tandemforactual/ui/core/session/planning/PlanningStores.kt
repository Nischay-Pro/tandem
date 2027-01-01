package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.BackupPhoto
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.PlanningSync
import app.tandemforactual.data.planning.PlanningTransport
import app.tandemforactual.data.planning.backupPhotos
import app.tandemforactual.data.planning.putAll
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.data.store.reasonFor
import app.tandemforactual.ui.core.session.PlanningKeyring
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.serialization.json.JsonObject

internal interface PlanningStoreAccess {
    var keyring: PlanningKeyring

    val hasDatabase: Boolean

    fun planningStore(budgetId: String): PlanningStore?

    /** The store for a change, or null after saying why when the budget is read-only. */
    suspend fun writableStore(budgetId: String): PlanningStore?

    /** Keeps the database open for [budgetId] now as the one [writableStore] writes to, however long a save waits. */
    fun pinned(budgetId: String): CoroutineContext

    fun planningSync(
        budgetId: String,
        transport: PlanningTransport,
    ): PlanningSync

    /** Every planning and profile record in the budget, or null when its planning store isn't open. */
    suspend fun backupRecords(budgetId: String): List<Triple<String, String, JsonObject>>?

    /** The receipt photos [records] name, read one at a time as the backup takes them. */
    fun backupPhotos(
        budgetId: String,
        records: List<Triple<String, String, JsonObject>>,
    ): List<BackupPhoto>

    /**
     * Writes every planning record back from a backup, all or none; records already on the device with the same id are
     * replaced.
     */
    suspend fun restore(
        budgetId: String,
        records: List<Triple<String, String, JsonObject>>,
        photoFiles: Map<String, String> = emptyMap(),
        saved: (Int) -> Unit = {},
    ): Int
}

internal class PinnedPlanningDatabase(
    val budgetId: String,
    val database: TandemDatabase,
) : AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<PinnedPlanningDatabase>
}

internal class PlanningStores(
    private val database: (budgetId: String) -> TandemDatabase?,
    private val writeLock: WriteLock,
    private val nowEpochMillis: () -> Long,
    private val onReadOnly: (ReadOnlyReason) -> Unit,
    private val vaultLocked: (budgetId: String) -> Boolean = { false },
) : PlanningStoreAccess {
    override var keyring = PlanningKeyring(null)

    override val hasDatabase: Boolean get() = database("") != null

    override fun planningStore(budgetId: String): PlanningStore? = databaseOf(budgetId)?.let { storeOn(it, budgetId) }

    override suspend fun writableStore(budgetId: String): PlanningStore? {
        val database = databaseToWrite(budgetId)
        writeLock.reasonFor(budgetId)?.let {
            onReadOnly(it)
            return null
        }
        return database?.let { storeOn(it, budgetId) }
    }

    override fun pinned(budgetId: String): CoroutineContext =
        databaseOf(budgetId)?.let { PinnedPlanningDatabase(budgetId, it) } ?: EmptyCoroutineContext

    private suspend fun databaseToWrite(budgetId: String): TandemDatabase? {
        val pinned = currentCoroutineContext()[PinnedPlanningDatabase]?.takeIf { it.budgetId == budgetId }
        return pinned?.database ?: databaseOf(budgetId)
    }

    /** Null for an encrypted budget whose vault isn't open, so its planning never lands in the main database. */
    private fun databaseOf(budgetId: String): TandemDatabase? = if (vaultLocked(budgetId)) null else database(budgetId)

    private fun storeOn(
        database: TandemDatabase,
        budgetId: String,
    ) = PlanningStore(
        database.planningRecordDao(),
        budgetId,
        { keyring.cipherFor(budgetId) },
        writeLock = writeLock,
        now = nowEpochMillis,
    )

    override fun planningSync(
        budgetId: String,
        transport: PlanningTransport,
    ): PlanningSync {
        val records = checkNotNull(databaseOf(budgetId)).planningRecordDao()
        return PlanningSync(records, budgetId, transport, writeLock = writeLock, now = nowEpochMillis)
    }

    override suspend fun backupRecords(budgetId: String): List<Triple<String, String, JsonObject>>? =
        planningStore(budgetId)?.backupRecords()

    override fun backupPhotos(
        budgetId: String,
        records: List<Triple<String, String, JsonObject>>,
    ): List<BackupPhoto> = planningStore(budgetId)?.backupPhotos(records).orEmpty()

    override suspend fun restore(
        budgetId: String,
        records: List<Triple<String, String, JsonObject>>,
        photoFiles: Map<String, String>,
        saved: (Int) -> Unit,
    ): Int {
        if (writableStore(budgetId) == null) return 0
        val database = databaseToWrite(budgetId) ?: return 0
        storeOn(database, budgetId).putAll(database, records, photoFiles, saved)
        return records.size
    }
}
