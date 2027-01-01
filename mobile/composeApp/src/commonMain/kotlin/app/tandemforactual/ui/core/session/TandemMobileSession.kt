package app.tandemforactual.ui.core.session

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.api.client.ActualLoginMethods
import app.tandemforactual.api.client.AuthenticatedDevice
import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.DirectBudgetSyncRemote
import app.tandemforactual.api.client.ServerCapabilities
import app.tandemforactual.api.client.ServerVersions
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.revokeCurrentDevice
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.database.BudgetSyncStateEntity
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.queued.WaitingActivity
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.BudgetSyncCoordinator
import app.tandemforactual.data.store.BudgetSyncSummary
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.ReadingOnly
import app.tandemforactual.data.store.ownTransactionEdits
import app.tandemforactual.data.store.textsNamedByWaitingWrites
import app.tandemforactual.ui.core.SERVER_SWITCH_WAIT_MILLIS
import app.tandemforactual.ui.core.automation.HeldEntry
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.activity.ActivityController
import app.tandemforactual.ui.core.session.banking.BankingController
import app.tandemforactual.ui.core.session.budget.BudgetEditQueue
import app.tandemforactual.ui.core.session.budget.BudgetEdits
import app.tandemforactual.ui.core.session.budget.CategoryLearningSettings
import app.tandemforactual.ui.core.session.budget.payeeRecordsWithQueuedEdits
import app.tandemforactual.ui.core.session.conflicts.ConflictController
import app.tandemforactual.ui.core.session.feedback.BudgetActionRunner
import app.tandemforactual.ui.core.session.insights.InsightsController
import app.tandemforactual.ui.core.session.planning.PlanningController
import app.tandemforactual.ui.core.session.planning.bankSyncSignFlips
import app.tandemforactual.ui.core.session.schedules.ScheduleActionController
import app.tandemforactual.ui.core.session.transactions.TransactionController
import app.tandemforactual.ui.core.state.AppCountingHolder
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_read_only_actual
import app.tandemforactual.ui.generated.resources.session_read_only_mode
import app.tandemforactual.ui.generated.resources.session_read_only_other_server
import app.tandemforactual.ui.generated.resources.session_read_only_sample
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** In-memory session state. Device credentials use a platform store; budget passwords are never persisted. */
internal class TandemMobileSession(
    override val apiClient: TandemApiClient,
    database: TandemDatabase?,
    override val nowEpochMillis: () -> Long,
    internal val credentialStore: DeviceCredentialStore? = null,
    budgetMutationQueuePersistenceOverride: BudgetMutationQueuePersistence? = null,
    override val currentDateIso: () -> String = ::platformTodayIsoDate,
    internal val openIdLoginProofState: OpenIdLoginProofState = OpenIdLoginProofState(nowEpochMillis),
    internal val revokeCurrentDeviceForSignOut: suspend () -> Unit = { apiClient.revokeCurrentDevice() },
    override val writeLock: SessionWriteLock = SessionWriteLock(database),
    internal val savedServerStore: DeviceCredentialStore? = null,
    internal val newServerClient: () -> TandemApiClient = { TandemApiClient(writeLock = ReadingOnly) },
    internal val budgetVault: EncryptedBudgetVault? = null,
    internal val serverSwitchWaitMillis: Long = SERVER_SWITCH_WAIT_MILLIS,
    internal val erasure: DeviceErasure? = null,
    betweenBulkBatches: suspend () -> Unit = {},
) : SessionHost {
    /** Bank providers, links and bank sync. */
    val banking =
        BankingController(
            apiClient,
            nowEpochMillis,
            { mainStorage?.database?.let(::AppPreferencesStore) },
            { budgetId -> planning.bankSyncSignFlips(budgetId) },
        ) { budgetId, password, message, action ->
            feedback.performBudgetAction(budgetId, password, message, action = action).also { readUnsentInCopy(budgetId) }
        }

    /** The switches that let Actual learn a payee's category from the entries saved. */
    val learning =
        CategoryLearningSettings(apiClient) { budgetId, password, message, action ->
            feedback.performBudgetAction(budgetId, password, message, action = action)
        }

    /** Budget checkup, change history, rule preview and export. */
    override val insights =
        InsightsController(
            apiClient,
            { budgetId, ids -> repository?.ownTransactionEdits(budgetId, ids).orEmpty() },
            { budgetId -> repository.let { if (it == null) emptySet() else it.textsNamedByWaitingWrites(budgetId) } },
        ) { budgetId, password, message, action ->
            feedback.performBudgetAction(budgetId, password, message, action = action)
        }

    /** Queued schedule actions and their status. */
    override val schedules = ScheduleActionController(this)

    /** The backup file picked for restoring, which outlives the screen so the app lock doesn't lose it. */
    internal val pickedBackup = HeldBackup()

    /** Messages, retries and the in-progress flag for budget changes made from any screen. */
    override val feedback = BudgetActionRunner(this)

    override val budgetActionMessage: UiText? get() = feedback.budgetActionMessage

    override val isPerformingBudgetAction: Boolean get() = feedback.isPerformingBudgetAction

    /** Budget edits saved on the device and sent to Actual in order. */
    override val budgetQueue: BudgetEditQueue = BudgetEditQueue(this) { budgetEdits }

    /** Budget changes: accounts, categories, payees, rules, templates and moves. */
    val budgetEdits: BudgetEdits = BudgetEdits(this, budgetQueue)

    /** Conflicting and uncertain writes. */
    override val conflicts = ConflictController(this)

    /** Transaction writes and undo. */
    val transactions = TransactionController(this, betweenBulkBatches)

    /** Activity pages and account activity. */
    val activity = ActivityController(this)

    internal inner class BudgetStorage(
        val database: TandemDatabase,
        val budgetId: String? = null,
    ) {
        val repository = LocalBudgetRepository(database, writeLock = writeLock, now = nowEpochMillis)
        val queuePersistence = LocalBudgetRepositoryMutationQueuePersistence(repository)
        val coordinator =
            BudgetSyncCoordinator(
                repository,
                DirectBudgetSyncRemote(apiClient),
            )
    }

    internal val mainStorage = database?.let { BudgetStorage(it) }
    internal var budgetStorage by mutableStateOf<BudgetStorage?>(null)
    internal val storage: BudgetStorage? get() = budgetStorage ?: mainStorage
    override val repository: LocalBudgetRepository? get() = storage?.repository

    /** The open vault holds only its own budget's planning, whichever budget asks while it is open. */
    private val planningDatabase = { budgetId: String -> (budgetStorage?.takeIf { it.budgetId == budgetId } ?: mainStorage)?.database }

    /** Goals, debts, retirement, reimbursements and the other planning records Actual doesn't hold. */
    override val planning =
        PlanningController(apiClient, planningDatabase, writeLock, nowEpochMillis, vaultLocked = ::vaultLocked) { reportReadOnly(it) }

    override val budgetMutationQueuePersistence: BudgetMutationQueuePersistence?
        get() = queuePersistenceOverride ?: storage?.queuePersistence
    internal val queuePersistenceOverride = budgetMutationQueuePersistenceOverride
    override val queueStorageFor = ::queueStorageOf
    override val preferencesStore: AppPreferencesStore? = database?.let(::AppPreferencesStore)
    override val sessionScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    override val syncCoordinator: BudgetSyncCoordinator? get() = storage?.coordinator

    val runningWork = RunningWork()

    var databaseGeneration by mutableStateOf(0)
        internal set

    internal val boundEncryptedBudgetId: String? get() = budgetStorage?.budgetId
    internal val boundEncryptedDatabase: TandemDatabase? get() = budgetStorage?.database

    /** Keeps the bound vault's unsent-edits marker current in main storage, so it's known while the vault is locked. */
    internal var vaultUnsentEditsWatch: Job? = null
    internal val vaultUnsentEditsMutex = Mutex()

    /** The bound encrypted budget and the vault holding its inbox, set only once that vault is saved. */
    internal var sealedInboxSource: Pair<String, EncryptedBudgetVault>? = null
    internal var heldEntries by mutableStateOf<Map<String, List<HeldEntry>>>(emptyMap())

    internal var encryptedStorageRequired by mutableStateOf<Set<String>>(emptySet())

    /** Budgets whose vault was open, or that were restored as encrypted, in this session; they stay locked without one. */
    internal val openedVaults = mutableSetOf<String>()
    internal val storedVaults = StoredVaults(budgetVault)

    var isUsingLocalServer by mutableStateOf(false)
        internal set

    /** The signed-in server's own local address, blank when it has none. Settings shows and edits this one. */
    var localServerAddress by mutableStateOf("")
        internal set

    var serverCapabilities by mutableStateOf<ServerCapabilities?>(null)
        internal set

    internal var capabilitiesCheckedAtEpochMs = 0L

    var serverVersions by mutableStateOf<ServerVersions?>(null)
        internal set

    /** The server [serverVersions] came from. */
    var serverVersionsServer by mutableStateOf<String?>(null)
        internal set

    override fun missingServerFeature(kind: BudgetReorderKind): String? = missingServerFeature(kind, serverCapabilities)

    override val readUnsentInCopy: suspend (String) -> Unit = { refreshUnsentInCopy(it) }

    var localServerError by mutableStateOf<UiText?>(null)
        internal set

    override var authenticatedDevice by mutableStateOf<AuthenticatedDevice?>(null)
        internal set

    var budgets by mutableStateOf<List<BudgetCatalogItem>>(emptyList())
        internal set

    /** The budgets kept on this device, for screens to collect; removals use update so concurrent ones keep each other's change. */
    internal val cachedBudgetsState = MutableStateFlow<List<BudgetCatalogItem>>(emptyList())

    var cachedBudgets: List<BudgetCatalogItem>
        get() = cachedBudgetsState.value
        internal set(value) {
            cachedBudgetsState.value = value
        }

    var budgetCatalogLoaded by mutableStateOf(false)
        internal set

    var budgetCatalogVersion by mutableStateOf(0)
        internal set

    override val replacedBudgets =
        ReplacedBudgets { if (isAuthenticated && budgetCatalogLoaded) budgets.mapTo(mutableSetOf()) { it.budgetId } else null }

    private var serverReachableState by mutableStateOf(false)

    /** Whether any call has told us if the server answers since launch or sign-out. */
    var serverReachabilityKnown by mutableStateOf(false)
        internal set

    override var isServerReachable: Boolean
        get() = serverReachableState
        set(value) {
            serverReachableState = value
            serverReachabilityKnown = true
        }

    /** Only a failed attempt counts: before the first one, the server is not shown as unreachable. */
    val serverUnreachable: Boolean get() = serverReachabilityKnown && !serverReachableState

    var hasCachedSnapshot by mutableStateOf(false)
        internal set

    var cachedSnapshotBudgetId by mutableStateOf("")
        internal set

    internal var observedBudgetId = ""

    internal val earlierCopies = EarlierCopyState()

    internal var connectedServerHeaders: Map<String, String> = emptyMap()

    var isSigningIn by mutableStateOf(false)
        internal set

    /** Whether the sign-in page is held as it is: from finishing a sign-in there until the page has left the screen. */
    var isFinishingSignIn by mutableStateOf(false)
        internal set

    /** How many sign-in pages are on screen, as one may still be closing while another opens; none behind the lock screen. */
    internal var signInPagesShown = 0

    /** Whether another sign-in has to wait for the one on the page. */
    val isSignInBusy: Boolean get() = isSigningIn || isFinishingSignIn

    /** Other servers this device stays signed in to, newest last. */
    var savedServers by mutableStateOf<List<SavedServer>>(emptyList())
        internal set

    var serverSwitchError by mutableStateOf<UiText?>(null)
        internal set

    /** The budget whose unsent changes [serverSwitchError] is about, when there is one. */
    var serverSwitchHeldUpBy by mutableStateOf<String?>(null)
        internal set

    /** Budgets on this device from another server than the signed-in one, which stay out of its list. */
    var otherServerBudgetIds by mutableStateOf<Set<String>>(emptySet())
        internal set

    /** Budgets the server lists for this person whose copy here is kept under another sign-in, so they stay closed. */
    var heldBudgets by mutableStateOf<List<HeldBudget>>(emptyList())
        internal set

    /** Budgets kept here that no current sign-in owns and the server doesn't list, so nobody can send their edits. */
    internal var abandonedBudgetIds: Set<String> = emptySet()

    internal val personMutex = Mutex()

    /** Held while who is signed in and which budgets are theirs change together, never around a request. Taken before the client's own lock. */
    internal val ownerMutex = Mutex()

    /** Clears what the platform shows of the open budget outside the app, once its owner is no longer signed in. */
    internal var onOwnerChanged: () -> Unit = {}

    /** Counts sign-outs that hid the budgets, so the app leaves the open one. */
    var hiddenSignOuts by mutableStateOf(0)
        internal set

    var isSwitchingServer by mutableStateOf(false)
        internal set

    internal val serverSwitchMutex = Mutex()

    /** Points the app's settings at the server a switch signed in to, as part of the switch, whoever asked for it. */
    internal var onServerSwitched: (SwitchedServer) -> Unit = {}

    /** True from "Add another server" until its sign-in ends. It and [addServerHeaders] are kept in [savedServerStore]. */
    var addingServer by mutableStateOf(false)
        internal set

    internal var addServerHeaders: Map<String, String> = emptyMap()

    /** Whether [addServerHeaders] are saved in [savedServerStore], for an add or its browser sign-in still waiting. */
    internal var addServerHeadersKept = false

    /** False after the saved-servers store couldn't be read, so they're unknown rather than none. */
    internal var savedServersReadable = true

    var signInError by mutableStateOf<UiText?>(null)
        internal set

    /** A sign-in waiting for a yes, because it would delete plans kept only on this device. Nothing has changed until then. */
    var signInQuestion by mutableStateOf<SignInQuestion?>(null)
        internal set

    /** The same for a switch to a saved server. */
    var switchQuestion by mutableStateOf<SwitchQuestion?>(null)
        internal set

    var actualLoginMethods by mutableStateOf<ActualLoginMethods?>(null)
        internal set

    var isLoadingLoginMethods by mutableStateOf(false)
        internal set

    var credentialStorageError by mutableStateOf<UiText?>(null)
        internal set

    var deviceRevocationError by mutableStateOf<UiText?>(null)
        internal set

    var signOutError by mutableStateOf<UiText?>(null)
        internal set

    var signOutNotice by mutableStateOf<UiText?>(null)
        internal set

    override var isSigningOut by mutableStateOf(false)
        internal set

    var isRevokingDevice by mutableStateOf(false)
        internal set

    var isCredentialStored by mutableStateOf(false)
        internal set

    var isRestoringStoredSession by mutableStateOf(false)
        internal set

    var isLoadingBudgets by mutableStateOf(false)
        internal set

    var budgetError by mutableStateOf<UiText?>(null)
        internal set

    internal var syncPresentation by mutableStateOf(SyncPresentationState())
    internal val synchronizationMutex = Mutex()

    /** Budgets whose last sync failed while another one was open, so Sync Center can say so. */
    internal var hiddenSyncFailures by mutableStateOf<Set<String>>(emptySet())
    internal var stoppedDownload by mutableStateOf<String?>(null)

    /** Per budget, how many changes only its copy here holds: what the app saved itself and hasn't got up. */
    var unsentInCopy by mutableStateOf<Map<String, Int>>(emptyMap())
        internal set

    /** Budgets whose copy failed to read last, so what only it holds is unknown. */
    internal var unreadableCopies by mutableStateOf<Set<String>>(emptySet())

    /** Per budget, the queued operations its copy didn't hold when it was last read. */
    var notInCopy by mutableStateOf<Map<String, Set<String>>>(emptyMap())
        internal set

    /** What ends the wait for a budget that is still opening. */
    internal val storageChanges = MutableStateFlow(StorageChanges())

    override val isSyncing: Boolean get() = syncPresentation.isSyncing

    /** How many transactions a foreground sync is saving on this device, once its download is done. */
    val savingTransactionCount: Int? get() = syncPresentation.savingTransactions

    var syncCompleteBudgetId by mutableStateOf<String?>(null)
        internal set

    override val syncError: UiText? get() = syncPresentation.error

    val syncRecovery: SyncRecovery get() = syncRecovery(syncPresentation.errorCode, syncPresentation.errorStatus)

    var budgetPasswordRejection by mutableStateOf<String?>(null)
        internal set

    var syncedTransactionCount by mutableStateOf(0)
    var cachedTransactionCount by mutableStateOf(0)
        internal set

    override var pendingWrites by mutableStateOf<List<OutboxOperationEntity>>(emptyList())

    var conflictRecordsByRecordId by mutableStateOf<Map<String, BudgetRecordEntity>>(emptyMap())
        internal set

    /** What transaction changes waiting to sync add to [waitingActivityBudgetId]'s months, until the synced months have them. */
    var waitingActivity by mutableStateOf(WaitingActivity())
        internal set

    var waitingActivityBudgetId by mutableStateOf("")
        internal set

    override var isSavingTransaction by mutableStateOf(false)

    override var transactionWriteMessage by mutableStateOf<UiText?>(null)

    override val scheduleActionEncryptionPasswords: MutableMap<String, String> = mutableMapOf()

    override suspend fun activeBudgetCacheOwner(): String? = signedInBudgetCacheOwner()

    override suspend fun budgetCacheOwnerForLocalEdit(): String? = cacheOwnerForLocalEdit()

    internal val readOnlyMode: Boolean get() = writeLock.current != null

    override fun clearTransactionWriteMessage() {
        transactionWriteMessage = null
        conflicts.clearFeedback()
    }

    override fun refuseWriteInReadOnlyMode(): Boolean {
        val reason = writeLock.current ?: return false
        transactionWriteMessage =
            when (reason) {
                ReadOnlyReason.SAMPLE_BUDGET -> uiText(Res.string.session_read_only_sample)
                ReadOnlyReason.ACTUAL_UNSUPPORTED -> uiText(Res.string.session_read_only_actual)
                ReadOnlyReason.LOCKED -> uiText(Res.string.session_read_only_mode)
                ReadOnlyReason.OTHER_SERVER -> uiText(Res.string.session_read_only_other_server)
            }
        transactions.showReadOnlyNotice(reason)
        return true
    }

    override fun reportReadOnly(reason: ReadOnlyReason) {
        transactions.showReadOnlyNotice(reason)
    }

    var lastSyncSummary by mutableStateOf<BudgetSyncSummary?>(null)
        internal set

    var localSyncState by mutableStateOf<BudgetSyncStateEntity?>(null)
        internal set

    var budgetDisplaySettings by mutableStateOf<BudgetDisplaySettings?>(null)
        internal set

    var budgetDisplaySettingsBudgetId by mutableStateOf<String?>(null)
        internal set

    /** The budget the record lists below belong to; blank while none has been loaded. */
    var recordsBudgetId by mutableStateOf("")
        internal set

    var transactionRecords by mutableStateOf<List<BudgetRecordEntity>>(emptyList())
        internal set

    /** The newest few uncategorized transactions; [uncategorizedCount] is how many there are. */
    var uncategorizedTransactionRecords by mutableStateOf<List<BudgetRecordEntity>>(emptyList())
        internal set

    var uncategorizedCount by mutableIntStateOf(0)
        internal set

    /** Review cards skipped so far; the uncategorized window grows by this so skipping never hides the rest. */
    var reviewSkipped by mutableIntStateOf(0)

    var activitySearchRecords by mutableStateOf<List<SearchableBudgetTransaction>>(emptyList())
        internal set

    var activitySearchRecordsBudgetId by mutableStateOf("")
        internal set

    /** The open budget's shared counting, built off the main thread. */
    val counting = AppCountingHolder(sessionScope)

    /** Counts the changes to the open budget's transactions, which counting rereads rather than holds; set for [countedRowsBudgetId]. */
    var countedRowsVersion by mutableIntStateOf(0)
        internal set

    var countedRowsBudgetId by mutableStateOf("")
        internal set

    override var storedPayeeRecords by mutableStateOf<List<BudgetRecordEntity>>(emptyList())
        private set

    private val shownPayeeRecords by derivedStateOf { budgetQueue.payeeRecordsWithQueuedEdits(storedPayeeRecords) }

    override var payeeRecords: List<BudgetRecordEntity>
        get() = shownPayeeRecords
        set(value) {
            storedPayeeRecords = value
        }

    override var categoryRecords by mutableStateOf<List<BudgetRecordEntity>>(emptyList())
        internal set

    override var categoryGroupRecords by mutableStateOf<List<BudgetRecordEntity>>(emptyList())
        internal set

    var budgetMonthIds by mutableStateOf<List<String>>(emptyList())
        internal set

    var selectedBudgetMonthRecord by mutableStateOf<BudgetRecordEntity?>(null)
        internal set

    var isLoadingSelectedBudgetMonth by mutableStateOf(true)
        internal set

    internal var selectedBudgetMonthObservationKey by mutableStateOf("")

    override var accountRecords by mutableStateOf<List<BudgetRecordEntity>>(emptyList())
        internal set

    /** True from the start of reading a budget's local records until its accounts have been read. */
    var isLoadingAccountRecords by mutableStateOf(false)
        internal set

    var accountGroupRecords by mutableStateOf<List<BudgetRecordEntity>>(emptyList())
        internal set

    var scheduleRecords by mutableStateOf<List<BudgetRecordEntity>>(emptyList())
        internal set

    override var ruleRecords by mutableStateOf<List<BudgetRecordEntity>>(emptyList())
        internal set

    override val isAuthenticated: Boolean
        get() = apiClient.isAuthenticated

    override suspend fun synchronize(
        budgetId: String,
        encryptionPassword: String?,
        sendQueuedWrites: Boolean,
        reconcileUncertainOperationId: String?,
        retryQueuedBudgetMutations: Boolean,
        background: Boolean,
    ): BudgetSyncSummary? {
        val sync: suspend () -> BudgetSyncSummary? = {
            openThenSynchronize(budgetId, encryptionPassword, background) {
                synchronizeSerialized(
                    budgetId = budgetId,
                    encryptionPassword = encryptionPassword,
                    sendQueuedWrites = sendQueuedWrites,
                    reconcileUncertainOperationId = reconcileUncertainOperationId,
                    retryQueuedBudgetMutations = retryQueuedBudgetMutations,
                    background = background,
                )
            }
        }
        val shown = !background && !encryptionPassword.isNullOrBlank() && canOpenAhead(budgetId)
        return if (shown) shownAsSyncing(budgetId, sync) else sync()
    }

    val canEditRules: Boolean get() = serverCapabilities?.supports("rule-edit") == true

    /** One reload at a time, so a reload that read before a sync can't put back the edits that sync just sent. */
    internal val localRecordsMutex = Mutex()

    override suspend fun loadLocalRecords(budgetId: String) = localRecordsMutex.withLock { loadCachedBudgetRecords(budgetId) }

    override suspend fun isCurrentIdentityCacheOwner(): Boolean = ownsBudgetCache()

    override suspend fun <T> sendForBudget(
        budgetId: String,
        send: suspend () -> T,
    ): T = sendAsOwner(budgetId, send)

    override fun clearCachedBudgetPresentation() = clearCachedBudgetRecords()
}
