package app.tandemforactual.ui.core.session.planning

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.WebDavClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.PendingPlanningChange
import app.tandemforactual.data.planning.PlanningKeyMismatchException
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.PlanningSync
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.WriteLock
import app.tandemforactual.data.store.budgetErasures
import app.tandemforactual.data.store.claimForSync
import app.tandemforactual.data.store.stopIfErasedSince
import app.tandemforactual.ui.core.session.HttpStatus
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.session.StartOverMark
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.session.recoverExpected
import app.tandemforactual.ui.core.state.PlanningSyncStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Planning records Actual doesn't hold, kept encrypted on the device and optionally shared through extension sync. */
internal class PlanningController private constructor(
    private val apiClient: TandemApiClient,
    private val database: (budgetId: String) -> TandemDatabase?,
    internal val writeLock: WriteLock,
    private val nowEpochMillis: () -> Long,
    /** Budgets this device has open with their Actual key; their planning key follows that key and is never replaced. */
    val budgetsOpenWithActualKey: StateFlow<Set<String>>,
    stores: PlanningStores,
    private val parts: PlanningParts,
) : PlanningStoreAccess by stores,
    AccountPlanning by parts.accounts,
    CoveragePlanning by parts.coverage,
    RetirementPlanning by parts.retirement,
    HouseholdPlanning by parts.household,
    SavingsPlanning by parts.savings,
    SavedViewsPlanning by parts.savedViews,
    TargetSnoozePlanning by parts.targetSnoozes,
    YearReviewPlanning by parts.yearReview {
    constructor(
        apiClient: TandemApiClient,
        database: (budgetId: String) -> TandemDatabase?,
        writeLock: WriteLock,
        nowEpochMillis: () -> Long,
        budgetsOpenWithActualKey: StateFlow<Set<String>> = apiClient.budgetsOpenWithKey,
        vaultLocked: (budgetId: String) -> Boolean = { false },
        onReadOnly: (ReadOnlyReason) -> Unit,
    ) : this(
        apiClient,
        database,
        writeLock,
        nowEpochMillis,
        budgetsOpenWithActualKey,
        PlanningStores(database, writeLock, nowEpochMillis, onReadOnly, vaultLocked),
    )

    private constructor(
        apiClient: TandemApiClient,
        database: (budgetId: String) -> TandemDatabase?,
        writeLock: WriteLock,
        nowEpochMillis: () -> Long,
        budgetsOpenWithActualKey: StateFlow<Set<String>>,
        stores: PlanningStores,
    ) : this(apiClient, database, writeLock, nowEpochMillis, budgetsOpenWithActualKey, stores, PlanningParts(stores))

    var syncStatus by mutableStateOf(PlanningSyncStatus.OFF)
        internal set

    /** Counts the sync outcomes saved, for what waits on a budget's first sync. */
    var syncsRecorded by mutableIntStateOf(0)
        private set

    suspend fun firstSyncDone(budgetId: String): Boolean = database(budgetId)?.let { LastPlanningSync.done(it, budgetId) } == true

    /** Records with changes extension sync hasn't stored yet, for the pending changes list. */
    var pendingChanges by mutableStateOf<List<PendingPlanningChange>>(emptyList())
        private set

    /** How much the server's extension sync stores per budget, once known; null when unknown or sync is off. */
    var serverBudgetBytes by mutableStateOf<Long?>(null)
        private set

    /** An expired sign-in was replaced, so planning details wait for the next sync instead of asking to sign in. */
    internal fun signedInAgain() {
        if (syncStatus == PlanningSyncStatus.SIGN_IN_EXPIRED) syncStatus = PlanningSyncStatus.WAITING
    }

    /** Opens the planning sync backend this device chose, one budget at a time. */
    internal val route =
        PlanningSyncRoute(apiClient, ::openDatabase, { keyring.key(it) }) { url, user, password ->
            WebDavClient.connect(url, user, password)
        }

    /** The backend this device chose, from its settings; turning sync off, or another choice, shows straight away. */
    internal var syncAccess: PlanningSyncAccess
        get() = route.access ?: PlanningSyncAccess(PlanningSyncBackend.OFF)
        set(value) {
            if (destinationChanged(route.access, value)) {
                syncStatus = if (value.backend == PlanningSyncBackend.OFF) PlanningSyncStatus.OFF else PlanningSyncStatus.WAITING
            }
            route.access = value
        }

    private val budgetBytes get() = apiClient.extensionBudgetBytes.takeIf { route.access?.backend == PlanningSyncBackend.GATEWAY }

    /**
     * Shares planning records through the backend this device chose: Tandem's extension service when the server runs
     * it, or a shared folder. It never blocks budget sync: any failure leaves the records on this device to try again.
     * A budget from another server is left alone, so its records never reach this one. Nothing is written once every budget
     * was erased after this [began].
     */
    suspend fun sync(
        budgetId: String,
        began: Int = budgetErasures.value,
    ) {
        try {
            syncUnlessErased(budgetId, began)
        } catch (error: CancellationException) {
            currentCoroutineContext().ensureActive()
            if (budgetErasures.value == began) throw error
        }
    }

    private suspend fun syncUnlessErased(
        budgetId: String,
        began: Int,
    ) {
        val database = openDatabase(budgetId) ?: return
        var ours = false
        val outcome =
            planningSyncOutcome {
                exchangingAlone(began) {
                    ours = writeLock.claimForSync(budgetId)
                    ours && exchange(database, budgetId)
                }
            }
        if (!ours) return
        planningExchangeLock.withLock {
            stopIfErasedSince(began)
            syncStatus = outcome
            if (outcome == PlanningSyncStatus.SYNCED) keyStatus.synced(budgetId)
            LastPlanningSync.save(database, budgetId, outcome, route.access?.backend == PlanningSyncBackend.OFF)
            syncsRecorded++
        }
    }

    /** The database holding [budgetId]'s planning, or null while it's an encrypted budget that isn't unlocked. */
    private fun openDatabase(budgetId: String): TandemDatabase? = database(budgetId).takeIf { planningStore(budgetId) != null }

    /** Runs one exchange over the chosen backend, holding [planningExchangeLock]; false when sync is off. */
    private suspend fun exchange(
        database: TandemDatabase,
        budgetId: String,
    ): Boolean =
        route
            .run(budgetId) { transport ->
                serverBudgetBytes = budgetBytes
                val dao = database.planningRecordDao()
                val sync = PlanningSync(dao, budgetId, transport, writeLock = writeLock, now = nowEpochMillis)
                withContext(Dispatchers.Default) {
                    try {
                        exchangePlanning(apiClient, keyring, sync, budgetId)
                        if (keyring.startOverMark(budgetId) is StartOverMark.Refused) keyring.setStartOverMark(budgetId, null)
                    } catch (mismatch: PlanningKeyMismatchException) {
                        keyring.learnRefusedKey(budgetId, mismatch.keyId)
                        keyStatus.couldNotUnwrap(budgetId, mismatch.keyId)
                        throw mismatch
                    }
                }
            }.also { serverBudgetBytes = budgetBytes }

    fun keyFollowsActual(budgetId: String): Boolean = planningKeyFollowsActual(budgetId, budgetsOpenWithActualKey.value)

    /**
     * Replaces the planning key and its recovery key, as after losing a device. Other devices need the new recovery key to
     * keep syncing; the lost one can't read anything synced afterwards.
     */
    suspend fun replacePlanningKey(budgetId: String): PlanningKeyReplacement {
        val began = budgetErasures.value
        val dao = openDatabase(budgetId)?.planningRecordDao() ?: return PlanningKeyReplacement.BUDGET_NOT_OPEN
        if (writableStore(budgetId) == null) return PlanningKeyReplacement.READ_ONLY
        if (keyFollowsActual(budgetId)) return PlanningKeyReplacement.FOLLOWS_ACTUAL_KEY
        val outcome =
            recoverExpected(
                {
                    var replaced = PlanningKeyReplacement.SYNC_OFF
                    exchangingAlone(began) {
                        route.run(budgetId) { transport ->
                            replaced =
                                withContext(Dispatchers.Default) {
                                    val sync = PlanningSync(dao, budgetId, transport, writeLock = writeLock, now = nowEpochMillis)
                                    replaceLostDeviceKey(keyring, sync, transport, budgetId)
                                }
                        }
                    }
                    replaced
                },
            ) { replacementFailure(it) }
        if (outcome == PlanningKeyReplacement.REPLACED) sync(budgetId, began)
        return outcome
    }

    /**
     * Uses the recovery key from another device once it's shown to unwrap the shared key as it is now, then tries planning
     * sync again. A key that doesn't, or that can't be checked, changes nothing. A start over still pending is settled
     * first, under the same lock as every planning exchange.
     */
    suspend fun useRecoveryKey(
        budgetId: String,
        key: ByteArray,
    ): RecoveryKeyEntry {
        val began = budgetErasures.value
        var opens: Boolean? = null
        expectedResult {
            exchangingAlone(began) {
                route.run(budgetId) { transport ->
                    withContext(Dispatchers.Default) {
                        val sync = planningSync(budgetId, transport)
                        settleStartOver(keyring, sync, budgetId)
                        opens = sync.opensSharedKey(key)
                        if (opens == true) {
                            keyring.setRecoveryKey(budgetId, key)
                            keyring.markRecoveryKeySaved(budgetId)
                        }
                    }
                }
            }
        }
        val entry =
            when (opens) {
                true -> RecoveryKeyEntry.USED
                false -> RecoveryKeyEntry.WRONG
                null -> RecoveryKeyEntry.UNCHECKED
            }
        if (entry == RecoveryKeyEntry.USED) sync(budgetId, began)
        return entry
    }

    /** Each budget's shared-key standing from this device's own planning syncs. */
    val keyStatus = PlanningKeyStatus()

    val startOver = PlanningStartOverController(apiClient, this)

    /** Keeps the state above in step with the open budget's planning records. */
    fun CoroutineScope.observe(budgetId: String) {
        val store = planningStore(budgetId) ?: return
        launch {
            val problem = database(budgetId)?.let { LastPlanningSync.problem(it, budgetId) }
            if (problem != null && syncStatus == PlanningSyncStatus.WAITING) syncStatus = problem
        }
        parts.observe(this, store, budgetId)
        launch { store.pendingChanges().collect { pendingChanges = it } }
    }

    private class PlanningParts(
        stores: PlanningStoreAccess,
    ) {
        val accounts = AccountPlanningState(stores)
        val coverage = CoveragePlanningState(stores)
        val retirement = RetirementPlanningState(stores) { coverage.settings }
        val household = HouseholdPlanningState(stores)
        val savings = SavingsPlanningState(stores)
        val savedViews = SavedViewsPlanningState(stores)
        val targetSnoozes = TargetSnoozeState(stores)
        val yearReview = YearReviewPlanningState(stores)

        fun observe(
            scope: CoroutineScope,
            store: PlanningStore,
            budgetId: String,
        ) {
            accounts.observe(scope, store)
            coverage.observe(scope, store)
            retirement.observe(scope, store, budgetId)
            household.observe(scope, store)
            savings.observe(scope, store)
            savedViews.observe(scope, store)
            targetSnoozes.observe(scope, store)
            yearReview.observe(scope, store, budgetId)
        }
    }
}

private fun destinationChanged(
    current: PlanningSyncAccess?,
    next: PlanningSyncAccess,
): Boolean =
    current == null ||
        next.backend != current.backend ||
        next.folder != current.folder ||
        next.webDavUrl != current.webDavUrl

/** A refusal whose key wasn't known yet takes the shared key this device just failed to unwrap. */
private fun PlanningKeyring.learnRefusedKey(
    budgetId: String,
    keyId: String,
) {
    val mark = startOverMark(budgetId)
    if (mark is StartOverMark.Refused && mark.keyId == null) setStartOverMark(budgetId, StartOverMark.Refused(keyId))
}

/** What an extension sync failure with HTTP [status] (null when unreachable) means for planning details. */
internal fun extensionFailureStatus(
    status: Int?,
    code: String? = null,
): PlanningSyncStatus =
    when {
        code == "quota_exceeded" -> PlanningSyncStatus.STORAGE_FULL
        status == HttpStatus.UNAUTHORIZED -> PlanningSyncStatus.SIGN_IN_EXPIRED
        status == HttpStatus.FORBIDDEN -> PlanningSyncStatus.NO_ACCESS
        status == HttpStatus.TOO_MANY_REQUESTS -> PlanningSyncStatus.BUSY
        else -> PlanningSyncStatus.WAITING
    }
