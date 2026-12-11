package app.tandemforactual.android

import android.content.Context
import androidx.core.net.toUri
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
import app.tandemforactual.android.tasker.recheckTaskerStates
import app.tandemforactual.android.tasker.sendToTasker
import app.tandemforactual.android.watch.PhoneWatch
import app.tandemforactual.api.client.DirectBudgetSyncRemote
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.TrustedCertificates
import app.tandemforactual.api.client.claimDueBankSync
import app.tandemforactual.api.client.runBudgetBankSync
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.DevicePlanningFolder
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
import app.tandemforactual.data.store.priceRiseAlert
import app.tandemforactual.data.store.readBudgetDisplaySettings
import app.tandemforactual.data.store.sharedBudgetId
import app.tandemforactual.data.store.uncategorizedAlert
import app.tandemforactual.data.store.upcomingBillsAlert
import app.tandemforactual.ui.core.automation.announceAfterSync
import app.tandemforactual.ui.core.automation.announceSyncFailure
import app.tandemforactual.ui.core.automation.budgetEventsAllowed
import app.tandemforactual.ui.core.automation.openSealedInbox
import app.tandemforactual.ui.core.session.BackgroundBudgetKey
import app.tandemforactual.ui.core.session.CardDueReminders
import app.tandemforactual.ui.core.session.OtherDeviceChangeNotices
import app.tandemforactual.ui.core.session.ReceiptPhotoReminders
import app.tandemforactual.ui.core.session.SyncNetwork
import app.tandemforactual.ui.core.session.planning.BackgroundPlanningBudget
import app.tandemforactual.ui.core.session.planning.BackgroundPlanningSync
import app.tandemforactual.ui.core.session.planning.BankSyncSignFlips
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.concurrent.TimeUnit
import kotlin.time.DurationUnit
import kotlin.time.toDuration
import kotlinx.coroutines.CancellationException

internal const val BACKGROUND_KEY_STORE = "background_budget_key"
internal const val PLANNING_KEY_STORE = "planning_keys"

/** Well inside WorkManager's ten minutes, leaving room for alerts after planning sync. */
private val PLANNING_SYNC_TIME_LIMIT = 2.toDuration(DurationUnit.MINUTES)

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
        val database =
            try {
                TandemProcess.database(applicationContext)
            } catch (_: Exception) {
                return Result.retry()
            }
        val credentialStore = AndroidDeviceCredentialStore(applicationContext)
        var apiClient: TandemApiClient? = null
        var notificationPreferences: Map<String, String>? = null
        val progress = BackgroundWorkProgress(applicationContext, BackgroundWork.SYNC)
        return try {
            val preferences = AppPreferencesStore(database).read().also(TrustedCertificates::restoreFrom)
            notificationPreferences = preferences
            val requested = inputData.getBoolean(BackgroundBudgetSyncScheduler.AFTER_AUTOMATION, false)
            if (preferences["backgroundSyncEnabled"] != "true" && !requested) return Result.success()
            val budgetId = sharedBudgetId(preferences) ?: return Result.success()
            val storedSession = credentialStore.read() ?: return Result.success()
            val writeLock = PreferenceWriteLock(database)
            val sessionClient =
                TandemApiClient(
                    allowInsecurePrivateNetwork = true,
                    budgetFiles = sealedBudgetFiles(applicationContext),
                    writeLock = writeLock,
                )
            apiClient = sessionClient
            val authenticatedDevice = sessionClient.restoreStoredSession(storedSession)
            if (budgetId !in authenticatedDevice.budgetIds) return Result.success()
            val budget = sessionClient.listBudgets().firstOrNull { it.budgetId == budgetId } ?: return Result.success()
            val password = if (budget.isEncrypted) backgroundPassword(budgetId) ?: return Result.success() else null
            val budgetDatabase = if (password == null) database else openVault(budgetId, password) ?: return Result.success()
            try {
                syncOpenBudget(OpenBudget(database, budgetDatabase, sessionClient, writeLock, budgetId, password), preferences, progress)
            } finally {
                if (budgetDatabase !== database) budgetDatabase.close()
            }
            TandemWidgets.refresh(applicationContext)
            PhoneWatch.publish(applicationContext, afterUnlock = false)
            Result.success()
        } catch (error: CancellationException) {
            throw error
        } catch (error: TandemApiException) {
            announceFailureToTasker(database, notificationPreferences, error)
            apiFailureResult(error, apiClient, credentialStore, notificationPreferences)
        } catch (error: BudgetSyncRemoteException) {
            if (syncFailureAlertAllowed(notificationPreferences)) {
                BudgetSystemNotifications.syncFailed(applicationContext)
            }
            announceFailureToTasker(database, notificationPreferences, error)
            error.httpStatus.toWorkResult()
        } catch (error: Exception) {
            if (syncFailureAlertAllowed(notificationPreferences)) {
                BudgetSystemNotifications.syncFailed(applicationContext)
            }
            announceFailureToTasker(database, notificationPreferences, error)
            Result.retry()
        } finally {
            apiClient?.close()
            progress.clear()
        }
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
        if (password != null) applySealedInbox(database, budgetDatabase, budgetId, password)
        val repository = LocalBudgetRepository(budgetDatabase, writeLock = open.writeLock) { System.currentTimeMillis() }
        val coordinator = BudgetSyncCoordinator(repository, DirectBudgetSyncRemote(sessionClient))
        var summary = sessionClient.withExclusiveSession { coordinator.synchronize(budgetId, password) }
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
            summary = sessionClient.withExclusiveSession { coordinator.synchronize(budgetId, password) }
        }
        planningSync().run(BackgroundPlanningBudget(sessionClient, budgetDatabase, budgetId, password != null), preferences, open.writeLock)
        postAlerts(database, budgetDatabase, repository, budgetId, preferences, summary, encrypted = password != null)
        if (NotificationPolicy.read(preferences).quietHours?.contains(LocalTime.now().let { it.hour * 60 + it.minute }) != true) {
            ReadOnlyNotifications.afterSync(applicationContext, database, repository, budgetId)
        }
        postOtherDeviceChanges(database, budgetDatabase, sessionClient, budgetId, preferences, password)
        announceToTasker(database, budgetDatabase, budgetId, preferences)
    }

    private suspend fun applySealedInbox(
        database: TandemDatabase,
        budgetDatabase: TandemDatabase,
        budgetId: String,
        password: String,
    ) {
        runCatching {
            val inbox = AndroidInboxFile.forBudget(applicationContext, budgetId)
            openSealedInbox(budgetDatabase, database, inbox, budgetId, password, LocalDate.now().toString())
        }
    }

    private suspend fun announceToTasker(
        database: TandemDatabase,
        budgetDatabase: TandemDatabase,
        budgetId: String,
        preferences: Map<String, String>,
    ) {
        runCatching {
            announceAfterSync(database, budgetDatabase, budgetId, preferences, LocalDate.now().toString(), System.currentTimeMillis()) {
                sendToTasker(applicationContext, it)
            }
            if (budgetEventsAllowed(preferences)) recheckTaskerStates(applicationContext)
        }
    }

    private suspend fun announceFailureToTasker(
        database: TandemDatabase,
        preferences: Map<String, String>?,
        error: Exception,
    ) {
        val signIn = (error as? TandemApiException)?.backgroundSyncFailureAction() == BackgroundSyncFailureAction.PAIR_AGAIN
        val message = applicationContext.getString(if (signIn) R.string.notification_sign_in else R.string.notification_sync_failed)
        runCatching {
            announceSyncFailure(database, preferences ?: return, message, System.currentTimeMillis()) {
                sendToTasker(applicationContext, it)
            }
        }
    }

    private fun planningSync() =
        BackgroundPlanningSync(
            AndroidDeviceCredentialStore(applicationContext, PLANNING_KEY_STORE),
            webDavPassword = { AndroidDeviceCredentialStore(applicationContext, BACKUP_WEBDAV_STORE).read() },
            openFolder = { location -> DevicePlanningFolder(PlanningFolderFiles(applicationContext, location.toUri())) },
            timeLimit = PLANNING_SYNC_TIME_LIMIT,
            now = System::currentTimeMillis,
        )

    private fun backgroundPassword(budgetId: String): String? = backgroundBudgetPassword(applicationContext, budgetId)

    /** Forgets the saved budget password only when it's confirmed wrong, not when the copy just can't be read now. */
    private suspend fun openVault(
        budgetId: String,
        password: String,
    ): TandemDatabase? {
        val vault = AndroidEncryptedBudgetVault(applicationContext)
        val opened = vault.open(budgetId, password)
        if (opened == null && vault.rejects(budgetId, password)) {
            AndroidDeviceCredentialStore(applicationContext, BACKGROUND_KEY_STORE).clear()
        }
        return opened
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
        val minute = LocalTime.now().let { it.hour * 60 + it.minute }
        if (policy.allows(AlertKind.NEEDS_REVIEW, minute)) {
            BudgetSystemNotifications.conflicts(applicationContext, summary.writesConflicted)
        }
        if (policy.allows(AlertKind.REJECTED_EDIT, minute)) {
            BudgetSystemNotifications.rejected(applicationContext, summary.writesRejected)
        }
        if (policy.allows(AlertKind.OVERSPENDING, minute)) {
            val message = overspendingAlert(repository, AppPreferencesStore(database), budgetId, YearMonth.now().toString())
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
        if (!policy.allows(AlertKind.OTHER_DEVICE_CHANGES, LocalTime.now().let { it.hour * 60 + it.minute })) return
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
    val format =
        java.text.NumberFormat.getCurrencyInstance().apply {
            settings?.currencyCode?.let { code -> runCatching { currency = java.util.Currency.getInstance(code) } }
        }
    val digits = settings?.currencyFractionDigits ?: 2
    return { minor -> format.format(java.math.BigDecimal.valueOf(minor, digits)) }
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
    RETRY,
    FINISH,
}

private fun syncFailureAlertAllowed(preferences: Map<String, String>?): Boolean =
    NotificationPolicy.read(preferences.orEmpty()).allows(AlertKind.SYNC_FAILURE, LocalTime.now().let { it.hour * 60 + it.minute })

internal fun TandemApiException.backgroundSyncFailureAction(): BackgroundSyncFailureAction {
    if (errorCode == "invalid_device_credential") return BackgroundSyncFailureAction.PAIR_AGAIN

    val status = httpStatus
    return when {
        status == null ||
            status == 401 ||
            status == 408 ||
            status == 429 ||
            status >= 500 -> {
            BackgroundSyncFailureAction.RETRY
        }

        status in 400..499 -> {
            BackgroundSyncFailureAction.FINISH
        }

        else -> {
            BackgroundSyncFailureAction.RETRY
        }
    }
}

private fun Int?.toWorkResult(): ListenableWorker.Result =
    when {
        this == null || this == 401 || this == 408 || this == 429 || this >= 500 -> ListenableWorker.Result.retry()
        this in 400..499 -> ListenableWorker.Result.success()
        else -> ListenableWorker.Result.retry()
    }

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
