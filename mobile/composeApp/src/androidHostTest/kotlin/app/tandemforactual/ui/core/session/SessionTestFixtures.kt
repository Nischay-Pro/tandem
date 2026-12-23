package app.tandemforactual.ui.core.session
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetMutationOutboxItem
import app.tandemforactual.data.store.LocalBudgetMutationQueueSnapshot
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.LocalRecordProjection
import app.tandemforactual.data.store.LocalWriteAction
import app.tandemforactual.data.store.LocalWriteRequest
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.enqueueWrite
import app.tandemforactual.ui.core.format.UiText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import org.jetbrains.compose.resources.StringResource

internal fun newDatabase(): TandemDatabase =
    Room
        .inMemoryDatabaseBuilder<TandemDatabase>()
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()

internal fun cachedRecord(
    recordType: String,
    recordId: String,
    revision: String,
    bodyJson: String,
) = RemoteBudgetRecord(
    budgetId = "budget-1",
    recordType = recordType,
    recordId = recordId,
    revision = revision,
    bodyJson = bodyJson,
    generation = "generation-1",
)

internal suspend fun seedOwnedBudget(
    database: TandemDatabase,
    records: List<RemoteBudgetRecord>,
    serverUrl: String = "http://127.0.0.1:1",
): LocalBudgetRepository {
    val repository = LocalBudgetRepository(database) { 1_000L }
    repository.applyFullSnapshot(
        budgetId = "budget-1",
        generation = "generation-1",
        cursor = "cursor-1",
        expectedCheckpoint = null,
        records = records,
    )
    AppPreferencesStore(database).putValue("internal:budget-cache-owner-v1", cacheOwner(serverUrl, "principal-old"))
    return repository
}

internal fun signedOutSession(database: TandemDatabase) =
    TandemMobileSession(
        TandemApiClient(allowInsecurePrivateNetwork = true),
        database,
        { 1_000L },
        currentDateIso = { "2026-11-12" },
    )

internal suspend fun seedCachedBudget(
    repository: LocalBudgetRepository,
    preferences: AppPreferencesStore,
    withPendingWrite: Boolean,
    saveOwner: Boolean = true,
    transactionBodyJson: String = """{"id":"txn-1","amount":1000,"account":"checking"}""",
) {
    repository.applyFullSnapshot(
        budgetId = "budget-1",
        generation = "generation-1",
        cursor = "cursor-1",
        expectedCheckpoint = null,
        records =
            listOf(
                RemoteBudgetRecord(
                    budgetId = "budget-1",
                    recordType = "transaction",
                    recordId = "txn-1",
                    revision = "revision-1",
                    bodyJson = transactionBodyJson,
                    generation = "generation-1",
                ),
            ),
    )
    if (saveOwner) {
        preferences.putValue("internal:budget-cache-owner-v1", cacheOwner("https://old.example.test", "principal-old"))
    }
    if (withPendingWrite) repository.enqueueSeedWrite()
}

/** An edit of the seeded budget's transaction that waits to be sent. */
internal suspend fun LocalBudgetRepository.enqueueSeedWrite() {
    enqueueWrite(
        LocalWriteRequest(
            operationId = "edit-1",
            idempotencyKey = "edit-key-1",
            budgetId = "budget-1",
            recordType = "transaction",
            recordId = "txn-1",
            action = LocalWriteAction.UPDATE,
            baseRevision = "revision-1",
            baseSnapshotJson = """{"id":"txn-1","amount":1000,"account":"checking"}""",
            patchJson = """{"amount":1100}""",
            optimisticJson = """{"id":"txn-1","amount":1100,"account":"checking"}""",
            createdAtEpochMs = 1_000L,
            optimisticProjection =
                LocalRecordProjection(
                    recordDate = "2026-11-01",
                    accountId = "checking",
                    categoryId = null,
                    payeeId = null,
                    amountMinor = 1100L,
                    budgetMonth = null,
                ),
        ),
    )
}

internal fun memoryCredentialStore(initial: String? = null) =
    object : DeviceCredentialStore {
        private var value: String? = initial

        override fun read(): String? = value

        override fun write(value: String) {
            this.value = value
        }

        override fun clear() {
            value = null
        }
    }

internal fun storedSession(
    serverUrl: String,
    principalId: String,
): String =
    """{"serverUrl":"$serverUrl","token":"saved-token","deviceId":"device-1","principalId":"$principalId","budgetIds":["budget-1"]}"""

internal fun cacheOwner(
    serverUrl: String,
    principalId: String,
): String = """{"serverUrl":"$serverUrl","principalId":"$principalId"}"""

internal fun activityTransaction(
    id: String,
    date: String,
    amountMinor: Long,
) = BudgetRecordEntity(
    budgetId = "budget-1",
    recordType = "transaction",
    recordId = id,
    remoteJson = "{}",
    remoteRevision = "1",
    localJson = null,
    localDeleted = false,
    remoteDeleted = false,
    syncGeneration = "generation-1",
    recordDate = date,
    accountId = "account-1",
    categoryId = null,
    payeeId = null,
    amountMinor = amountMinor,
    budgetMonth = date.take(7),
)

internal fun pendingTransactionWrite(
    action: String = "UPDATE",
    status: String = "queued",
    serverOperationId: String? = null,
) = OutboxOperationEntity(
    operationId = "operation-1",
    idempotencyKey = "key-1",
    budgetId = "budget-1",
    recordType = "transaction",
    recordId = "transaction-1",
    action = action,
    baseRevision = "revision-1",
    baseSnapshotJson = "{}",
    patchJson = "{}",
    optimisticJson = "{}",
    optimisticRecordDate = null,
    optimisticAccountId = null,
    optimisticCategoryId = null,
    optimisticPayeeId = null,
    optimisticAmountMinor = null,
    optimisticBudgetMonth = null,
    status = status,
    attemptCount = 0,
    serverOperationId = serverOperationId,
    lastErrorCode = null,
    createdAtEpochMs = 1L,
    updatedAtEpochMs = 1L,
)

internal fun budgetMutationItem(move: QueuedBudgetReorder) =
    LocalBudgetMutationOutboxItem(
        operationId = move.operationId,
        budgetId = move.budgetId,
        action = move.kind.name,
        recordId = move.itemId,
        patchJson = encodeBudgetReorderQueue(BudgetReorderQueueState().enqueue(move)),
        createdAtEpochMs = 1L,
    )

internal class InMemoryBudgetMutationQueuePersistence(
    var items: List<LocalBudgetMutationOutboxItem> = emptyList(),
    var metadataJson: String? = null,
    var readFailuresRemaining: Int = 0,
) : BudgetMutationQueuePersistence {
    var replaceCount = 0
        private set

    var replaceGate: CompletableDeferred<Unit>? = null

    val replaceStarted = CompletableDeferred<Unit>()

    override suspend fun read(): LocalBudgetMutationQueueSnapshot {
        if (readFailuresRemaining > 0) {
            readFailuresRemaining -= 1
            error("temporary local read failure")
        }
        return LocalBudgetMutationQueueSnapshot(items.map(::toEntity), metadataJson)
    }

    override suspend fun replace(
        items: List<LocalBudgetMutationOutboxItem>,
        metadataJson: String,
        supersededOperationIds: Set<String>,
    ) {
        replaceStarted.complete(Unit)
        replaceGate?.let { gate ->
            replaceGate = null
            gate.await()
        }
        replaceCount += 1
        this.items = items
        this.metadataJson = metadataJson
    }

    private fun toEntity(item: LocalBudgetMutationOutboxItem) =
        OutboxOperationEntity(
            operationId = item.operationId,
            idempotencyKey = "budget-mutation:${item.operationId}",
            budgetId = item.budgetId,
            recordType = "budget-mutation",
            recordId = item.recordId,
            action = item.action,
            baseRevision = null,
            baseSnapshotJson = null,
            patchJson = item.patchJson,
            optimisticJson = null,
            optimisticRecordDate = null,
            optimisticAccountId = null,
            optimisticCategoryId = null,
            optimisticPayeeId = null,
            optimisticAmountMinor = null,
            optimisticBudgetMonth = null,
            status = "queued",
            attemptCount = 0,
            serverOperationId = null,
            lastErrorCode = null,
            createdAtEpochMs = item.createdAtEpochMs,
            updatedAtEpochMs = item.createdAtEpochMs,
        )
}

/** Which message this is, whatever it names. */
internal fun UiText?.resource(): StringResource? = (this as? UiText.Resource)?.resource
