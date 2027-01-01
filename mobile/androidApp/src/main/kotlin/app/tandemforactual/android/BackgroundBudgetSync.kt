package app.tandemforactual.android

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.tandemforactual.android.tasker.sendToTasker
import app.tandemforactual.android.watch.PhoneWatch
import app.tandemforactual.api.client.BUDGET_KEY_UNSUPPORTED_ERROR
import app.tandemforactual.api.client.DirectBudgetSyncRemote
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.TrustedCertificates
import app.tandemforactual.api.client.claimDueBankSync
import app.tandemforactual.api.client.forgetSession
import app.tandemforactual.api.client.listBudgets
import app.tandemforactual.api.client.openAheadOfSync
import app.tandemforactual.api.client.restoreBackgroundSession
import app.tandemforactual.api.client.runBudgetBankSync
import app.tandemforactual.api.client.storedSessionIsActive
import app.tandemforactual.api.client.withExclusiveSession
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AlertKind
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.BudgetSyncCoordinator
import app.tandemforactual.data.store.BudgetSyncRemoteException
import app.tandemforactual.data.store.BudgetSyncSummary
import app.tandemforactual.data.store.LocalAlert
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.NotificationPolicy
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.data.store.forBudget
import app.tandemforactual.data.store.largeTransactionAlert
import app.tandemforactual.data.store.overspendingAlert
import app.tandemforactual.data.store.overspendingForBudget
import app.tandemforactual.data.store.ownedByAnotherServer
import app.tandemforactual.data.store.priceRiseAlert
import app.tandemforactual.data.store.readBudgetDisplaySettings
import app.tandemforactual.data.store.sharedBudgetId
import app.tandemforactual.data.store.uncategorizedAlert
import app.tandemforactual.data.store.upcomingBillsAlert
import app.tandemforactual.ui.core.automation.announceSyncFailure
import app.tandemforactual.ui.core.format.formatBudgetCurrency
import app.tandemforactual.ui.core.session.BackgroundBudgetKey
import app.tandemforactual.ui.core.session.CardDueReminders
import app.tandemforactual.ui.core.session.OtherDeviceChangeNotices
import app.tandemforactual.ui.core.session.ReceiptPhotoReminders
import app.tandemforactual.ui.core.session.SyncNetwork
import app.tandemforactual.ui.core.session.budget.holdingLostWithCopy
import app.tandemforactual.ui.core.session.planning.BackgroundPlanningBudget
import app.tandemforactual.ui.core.session.planning.BankSyncSignFlips
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.concurrent.TimeUnit

internal const val BACKGROUND_KEY_STORE = "background_budget_key"
internal const val PLANNING_KEY_STORE = "planning_keys"
internal const val SAVED_SERVERS_STORE = "saved_servers"

private const val MINUTES_PER_HOUR = 60
private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_REQUEST_TIMEOUT = 408
private const val HTTP_TOO_MANY_REQUESTS = 429
private const val HTTP_SERVER_ERROR = 500
private val HTTP_CLIENT_ERRORS = 400..499

/** [budgetId]'s password while "Schedule background sync" keeps it on this device. */
internal fun backgroundBudgetPassword(
    context: Context,
    budgetId: String,
): String? =
    BackgroundBudgetKey
        .decode(runCatching { AndroidDeviceCredentialStore(context, BACKGROUND_KEY_STORE).read() }.getOrNull())
        ?.takeIf { it.first == budgetId }
        ?.second

internal object BackgroundBudgetSyncScheduler {
    const val UNIQUE_WORK_NAME = "tandem-selected-budget-sync"
    private const val INTERVAL_HOURS = 6L

    fun update(
        context: Context,
        enabled: Boolean,
        network: SyncNetwork,
        budgetId: String,
    ) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (!enabled || budgetId.isBlank()) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }
        workManager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            periodicRequest(network),
        )
    }

    internal fun periodicRequest(network: SyncNetwork): PeriodicWorkRequest =
        PeriodicWorkRequestBuilder<BackgroundBudgetSyncWorker>(INTERVAL_HOURS, TimeUnit.HOURS)
            .setConstraints(constraints(network))
            .build()

    /** One sync after an automation app adds a transaction; it runs even when scheduled sync is off. */
    internal fun afterAutomationRequest(network: SyncNetwork): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<BackgroundBudgetSyncWorker>()
            .setConstraints(constraints(network))
            .setInputData(workDataOf(AFTER_AUTOMATION to true))
            .build()

    private fun constraints(network: SyncNetwork): Constraints =
        Constraints
            .Builder()
            .setRequiredNetworkType(
                when (network) {
                    SyncNetwork.WIFI -> NetworkType.UNMETERED
                    SyncNetwork.MOBILE_DATA -> NetworkType.METERED
                    SyncNetwork.ANY -> NetworkType.CONNECTED
                },
            ).build()

    internal const val AFTER_AUTOMATION = "afterAutomation"
}

class BackgroundBudgetSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        val database = openDatabase() ?: return Result.retry()
        val credentialStore = AndroidDeviceCredentialStore(applicationContext)
        val attempt = SyncAttempt()
        val progress = BackgroundWorkProgress(applicationContext, BackgroundWork.SYNC)
        return try {
            val error = backgroundSyncFailure { syncIfDue(database, credentialStore, progress, attempt) }
            when (error) {
                null -> {
                    Result.success()
                }

                is TandemApiException -> {
                    announceFailureToTasker(database, attempt.preferences, error)
                    apiFailureResult(error, attempt.client, credentialStore, attempt.preferences)
                }

                else -> {
                    if (syncFailureAlertAllowed(attempt.preferences)) {
                        BudgetSystemNotifications.syncFailed(applicationContext)
                    }
                    announceFailureToTasker(database, attempt.preferences, error)
                    if (error is BudgetSyncRemoteException) error.httpStatus.toWorkResult() else Result.retry()
                }
            }
        } finally {
            attempt.client?.close()
            progress.clear()
        }
    }

    private fun openDatabase(): TandemDatabase? =
        try {
            TandemProcess.database(applicationContext)
        } catch (_: Exception) {
            null
        }

    private suspend fun syncIfDue(
        database: TandemDatabase,
        credentialStore: AndroidDeviceCredentialStore,
        progress: BackgroundWorkProgress,
        attempt: SyncAttempt,
    ) {
        val preferences = AppPreferencesStore(database).read().also(TrustedCertificates::restoreFrom)
        attempt.preferences = preferences
        val requested = inputData.getBoolean(BackgroundBudgetSyncScheduler.AFTER_AUTOMATION, false)
        val budgetId =
            sharedBudgetId(preferences)
                ?.takeIf { preferences["backgroundSyncEnabled"] == "true" || requested }
                ?.takeUnless { ownedByAnotherServer(preferences, it) }
        val storedSession =
            budgetId
                ?.let { signInFor(database, credentialStore, preferences) }
                ?.takeIf { storedSessionIsActive(it, preferences) }
        if (budgetId != null && storedSession != null) {
            syncBudget(database, budgetId, storedSession, preferences, progress, attempt)
        }
    }

    private suspend fun signInFor(
        database: TandemDatabase,
        credentialStore: AndroidDeviceCredentialStore,
        preferences: Map<String, String>,
    ): String? =
        backgroundSignIn(
            credentialStore,
            told = preferences[LOST_SIGN_IN_TOLD] == "true",
            markTold = { AppPreferencesStore(database).putValue(LOST_SIGN_IN_TOLD, it.toString()) },
        ) {
            syncFailureAlertAllowed(preferences).also { if (it) BudgetSystemNotifications.signInRequired(applicationContext) }
        }

    private suspend fun syncBudget(
        database: TandemDatabase,
        budgetId: String,
        storedSession: String,
        preferences: Map<String, String>,
        progress: BackgroundWorkProgress,
        attempt: SyncAttempt,
    ) {
        val writeLock = PreferenceWriteLock(database)
        val sessionClient =
            TandemApiClient(
                allowInsecurePrivateNetwork = true,
                budgetFiles = sealedBudgetFiles(applicationContext),
                writeLock = writeLock,
            )
        attempt.client = sessionClient
        val authenticatedDevice = sessionClient.restoreBackgroundSession(storedSession) ?: return
        val budget =
            if (budgetId in authenticatedDevice.budgetIds) sessionClient.listBudgets().firstOrNull { it.budgetId == budgetId } else null
        val access = budget?.let { budgetAccess(database, budgetId, it.isEncrypted) } ?: return
        val budgetDatabase = access.second
        try {
            syncOpenBudget(OpenBudget(database, budgetDatabase, sessionClient, writeLock, budgetId, access.first), preferences, progress)
        } finally {
            if (budgetDatabase !== database) budgetDatabase.close()
        }
        TandemWidgets.refresh(applicationContext)
        PhoneWatch.publish(applicationContext, afterUnlock = false)
    }

    /** The budget's password and the database to sync it into, or null when this device can't open it in the background. */
    private suspend fun budgetAccess(
        database: TandemDatabase,
        budgetId: String,
        encrypted: Boolean,
    ): Pair<String?, TandemDatabase>? {
        val password = if (encrypted) backgroundBudgetPassword(applicationContext, budgetId) ?: return null else null
        val budgetDatabase = if (password == null) database else openBackgroundVault(applicationContext, budgetId, password)
        return budgetDatabase?.let { password to it }
    }

    private suspend fun syncOpenBudget(
        open: OpenBudget,
        preferences: Map<String, String>,
        progress: BackgroundWorkProgress,
    ) {
        val database = open.database
        val budgetDatabase = open.budgetDatabase
        val sessionClient = open.client
        val budgetId = open.budgetId
        val password = open.password
        progress.show(R.string.progress_syncing_budget)
        if (password != null) applyBackgroundSealedInbox(applicationContext, database, budgetDatabase, budgetId, password)
        val repository = LocalBudgetRepository(budgetDatabase, writeLock = open.writeLock) { System.currentTimeMillis() }
        val coordinator = BudgetSyncCoordinator(repository, DirectBudgetSyncRemote(sessionClient), sessionClient.signedInErasures)
        // A sync holds a lock every budget shares, so the wait for a slow key comes first.
        if (password != null) sessionClient.openAheadOfSync(budgetId, password, repository)
        val sync: suspend () -> BudgetSyncSummary = {
            repository.holdingLostWithCopy(sessionClient, budgetId, password) {
                sessionClient.withExclusiveSession { coordinator.synchronize(budgetId, password) }
            }
        }
        var summary = sync()
        val banksSynced =
            syncBanksIfDue(
                sessionClient,
                budgetId,
                password,
                AppPreferencesStore(database),
                flippedAccounts = {
                    BankSyncSignFlips.read(budgetDatabase, AndroidDeviceCredentialStore(applicationContext, PLANNING_KEY_STORE), budgetId)
                },
                onFailure = {
                    if (syncFailureAlertAllowed(preferences)) BudgetSystemNotifications.bankSyncFailed(applicationContext)
                },
            ) { progress.show(R.string.progress_syncing_banks) }
        if (banksSynced) {
            summary = sync()
        }
        backgroundPlanningSync(applicationContext).run(
            BackgroundPlanningBudget(sessionClient, budgetDatabase, budgetId, password != null),
            preferences,
            open.writeLock,
        )
        postAlerts(database, budgetDatabase, repository, budgetId, preferences, summary, encrypted = password != null)
        if (NotificationPolicy.read(preferences).quietHours?.contains(minuteOfDay()) != true) {
            ReadOnlyNotifications.afterSync(applicationContext, database, repository, budgetId)
        }
        postOtherDeviceChanges(database, budgetDatabase, sessionClient, budgetId, preferences, password)
        announceSyncToTasker(applicationContext, database, budgetDatabase, budgetId, preferences)
    }

    private suspend fun announceFailureToTasker(
        database: TandemDatabase,
        preferences: Map<String, String>?,
        error: Exception,
    ) {
        val message =
            applicationContext.getString(
                when ((error as? TandemApiException)?.backgroundSyncFailureAction()) {
                    BackgroundSyncFailureAction.PAIR_AGAIN -> R.string.notification_sign_in
                    BackgroundSyncFailureAction.UPDATE_TANDEM -> R.string.notification_update_required
                    else -> R.string.notification_sync_failed
                },
            )
        runCatching {
            announceSyncFailure(database, preferences ?: return, message, System.currentTimeMillis()) {
                sendToTasker(applicationContext, it)
            }
        }
    }

    private suspend fun postAlerts(
        database: TandemDatabase,
        budgetDatabase: TandemDatabase,
        repository: LocalBudgetRepository,
        budgetId: String,
        preferences: Map<String, String>,
        summary: BudgetSyncSummary,
        encrypted: Boolean,
    ) {
        val policy = NotificationPolicy.read(preferences)
        val post = { alert: LocalAlert -> BudgetSystemNotifications.post(applicationContext, policy.forBudget(alert, encrypted)) }
        val minute = minuteOfDay()
        if (policy.allows(AlertKind.NEEDS_REVIEW, minute)) {
            BudgetSystemNotifications.conflicts(applicationContext, summary.writesConflicted)
        }
        if (policy.allows(AlertKind.REJECTED_EDIT, minute)) {
            BudgetSystemNotifications.rejected(applicationContext, summary.writesRejected)
        }
        if (policy.allows(AlertKind.OVERSPENDING, minute)) {
            val month = YearMonth.now().toString()
            val message = overspendingAlert(repository, AppPreferencesStore(database), budgetId, month, policy::shownName)
            BudgetSystemNotifications.overspending(applicationContext, policy.overspendingForBudget(message, encrypted))
        }
        val store = AppPreferencesStore(database)
        val today = LocalDate.now().toString()
        val format = currencyFormatter(repository, budgetId)
        if (policy.allows(AlertKind.UPCOMING_BILLS, minute)) {
            upcomingBillsAlert(repository, store, budgetId, today, policy, format)?.let(post)
        }
        if (policy.allows(AlertKind.CARD_DUE, minute)) {
            val keys = AndroidDeviceCredentialStore(applicationContext, PLANNING_KEY_STORE)
            CardDueReminders.alert(database, budgetDatabase, keys, repository, budgetId, today, policy, format)?.let(post)
        }
        val planningKeys = AndroidDeviceCredentialStore(applicationContext, PLANNING_KEY_STORE)
        ReceiptPhotoReminders
            .alert(database, budgetDatabase, planningKeys, budgetId, System.currentTimeMillis())
            ?.takeIf { policy.allows(AlertKind.RECEIPT_PHOTOS, minute) }
            ?.let(post)
        if (policy.allows(AlertKind.LARGE_TRANSACTION, minute)) {
            largeTransactionAlert(repository, store, budgetId, today, policy, format)?.let(post)
        }
        if (policy.allows(AlertKind.PRICE_RISE, minute)) {
            priceRiseAlert(repository, store, budgetId, today, policy, format)?.let(post)
        }
        uncategorizedAlert(repository, store, budgetId, today, policy, minute, format)?.let(post)
    }

    private suspend fun postOtherDeviceChanges(
        database: TandemDatabase,
        budgetDatabase: TandemDatabase,
        client: TandemApiClient,
        budgetId: String,
        preferences: Map<String, String>,
        password: String?,
    ) {
        val policy = NotificationPolicy.read(preferences)
        if (!policy.allows(AlertKind.OTHER_DEVICE_CHANGES, minuteOfDay())) return
        val keys = AndroidDeviceCredentialStore(applicationContext, PLANNING_KEY_STORE)
        OtherDeviceChangeNotices.alert(database, budgetDatabase, keys, client, budgetId, password)?.let {
            BudgetSystemNotifications.post(applicationContext, policy.forBudget(it, password != null))
        }
    }

    private suspend fun apiFailureResult(
        error: TandemApiException,
        apiClient: TandemApiClient?,
        credentialStore: AndroidDeviceCredentialStore,
        notificationPreferences: Map<String, String>?,
    ): Result =
        when (error.backgroundSyncFailureAction()) {
            BackgroundSyncFailureAction.PAIR_AGAIN -> {
                apiClient?.let { client -> runCatching { client.forgetSession() } }
                runCatching { credentialStore.clear() }
                if (syncFailureAlertAllowed(notificationPreferences)) {
                    BudgetSystemNotifications.signInRequired(applicationContext)
                }
                Result.success()
            }

            BackgroundSyncFailureAction.UPDATE_TANDEM -> {
                if (syncFailureAlertAllowed(notificationPreferences)) {
                    BudgetSystemNotifications.updateRequired(applicationContext)
                }
                Result.success()
            }

            BackgroundSyncFailureAction.RETRY -> {
                if (syncFailureAlertAllowed(notificationPreferences)) {
                    BudgetSystemNotifications.syncFailed(applicationContext)
                }
                Result.retry()
            }

            BackgroundSyncFailureAction.FINISH -> {
                if (syncFailureAlertAllowed(notificationPreferences)) {
                    BudgetSystemNotifications.syncFailed(applicationContext)
                }
                Result.success()
            }
        }
}

private suspend fun currencyFormatter(
    repository: LocalBudgetRepository,
    budgetId: String,
): (Long) -> String {
    val settings = repository.readBudgetDisplaySettings(budgetId)
    return { minor -> formatBudgetCurrency(minor, settings) }
}

private class SyncAttempt {
    var client: TandemApiClient? = null
    var preferences: Map<String, String>? = null
}

private class OpenBudget(
    val database: TandemDatabase,
    val budgetDatabase: TandemDatabase,
    val client: TandemApiClient,
    val writeLock: PreferenceWriteLock,
    val budgetId: String,
    val password: String?,
)

internal enum class BackgroundSyncFailureAction {
    PAIR_AGAIN,
    UPDATE_TANDEM,
    RETRY,
    FINISH,
}

private fun syncFailureAlertAllowed(preferences: Map<String, String>?): Boolean =
    NotificationPolicy.read(preferences.orEmpty()).allows(AlertKind.SYNC_FAILURE, minuteOfDay())

private fun minuteOfDay(): Int = LocalTime.now().let { it.hour * MINUTES_PER_HOUR + it.minute }

internal fun TandemApiException.backgroundSyncFailureAction(): BackgroundSyncFailureAction =
    when {
        errorCode == "invalid_device_credential" -> BackgroundSyncFailureAction.PAIR_AGAIN
        errorCode == BUDGET_KEY_UNSUPPORTED_ERROR -> BackgroundSyncFailureAction.UPDATE_TANDEM
        httpStatus.isRetryableStatus() -> BackgroundSyncFailureAction.RETRY
        httpStatus.isClientError() -> BackgroundSyncFailureAction.FINISH
        else -> BackgroundSyncFailureAction.RETRY
    }

private fun Int?.toWorkResult(): ListenableWorker.Result =
    when {
        isRetryableStatus() -> ListenableWorker.Result.retry()
        isClientError() -> ListenableWorker.Result.success()
        else -> ListenableWorker.Result.retry()
    }

private fun Int?.isRetryableStatus(): Boolean =
    this == null || this == HTTP_UNAUTHORIZED || this == HTTP_REQUEST_TIMEOUT || this == HTTP_TOO_MANY_REQUESTS || this >= HTTP_SERVER_ERROR

private fun Int?.isClientError(): Boolean = this != null && this in HTTP_CLIENT_ERRORS

/** Runs bank sync on Actual's Automatic syncing schedule even while Tandem is closed; a failing bank doesn't stop the rest. */
internal suspend fun syncBanksIfDue(
    client: TandemApiClient,
    budgetId: String,
    password: String?,
    preferences: AppPreferencesStore,
    flippedAccounts: suspend () -> Set<String>,
    onFailure: (TandemApiException) -> Unit,
    onStart: () -> Unit,
): Boolean {
    if (!client.claimDueBankSync(budgetId, password, preferences, System.currentTimeMillis())) return false
    onStart()
    try {
        client.runBudgetBankSync(budgetId, password, flippedAccounts())
    } catch (error: TandemApiException) {
        onFailure(error)
    }
    return true
}
