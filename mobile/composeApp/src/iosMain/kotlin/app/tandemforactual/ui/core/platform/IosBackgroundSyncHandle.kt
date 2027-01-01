package app.tandemforactual.ui.core.platform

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
import app.tandemforactual.data.database.EncryptedDatabaseUnavailableException
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AlertKind
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.BudgetSyncCoordinator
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
import app.tandemforactual.ui.core.BACKGROUND_SYNC_ENABLED_KEY
import app.tandemforactual.ui.core.BACKUP_WEBDAV_KEYCHAIN
import app.tandemforactual.ui.core.INVALID_DEVICE_CREDENTIAL_ERROR_CODE
import app.tandemforactual.ui.core.PLANNING_KEYS_KEYCHAIN
import app.tandemforactual.ui.core.automation.openSealedInbox
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.monthIdOf
import app.tandemforactual.ui.core.format.platformMinuteOfDay
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.CardDueReminders
import app.tandemforactual.ui.core.session.OtherDeviceChangeNotices
import app.tandemforactual.ui.core.session.ReadOnlyAlerts
import app.tandemforactual.ui.core.session.ReceiptPhotoReminders
import app.tandemforactual.ui.core.session.budget.holdingLostWithCopy
import app.tandemforactual.ui.core.session.expectedResult
import app.tandemforactual.ui.core.session.planning.BackgroundPlanningBudget
import app.tandemforactual.ui.core.session.planning.BackgroundPlanningSync
import app.tandemforactual.ui.core.session.planning.BankSyncSignFlips
import kotlin.time.Clock
import kotlin.time.DurationUnit
import kotlin.time.toDuration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Runs the selected cached budget's regular sync coordinator for an iOS background task. */
class IosBackgroundSyncHandle internal constructor(
    private val job: Job,
) {
    fun cancel() {
        job.cancel()
    }
}

/** Counts and preference-filtered alert decisions returned to the native notification center. */
private data class IosBackgroundSyncAlerts(
    val taskSucceeded: Boolean,
    val notifySyncFailure: Boolean = false,
    val notifyUpdateRequired: Boolean = false,
    val conflictCount: Int = 0,
    val rejectedCount: Int = 0,
    val overspendingMessage: String? = null,
)

/**
 * Swift's BGTaskScheduler host calls this and completes its task from the callback; [afterAutomation] syncs once even
 * with scheduled sync off, after Shortcuts or Siri added a transaction.
 */
fun startIosBackgroundBudgetSync(
    afterAutomation: Boolean,
    completion: (Boolean, Boolean, Boolean, Int, Int, String?) -> Unit,
): IosBackgroundSyncHandle {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val job =
        scope.launch {
            val alerts = runSelectedBudgetBackgroundSync(afterAutomation)
            expectedResult { runDueAutomaticBackup() }
            runCatching {
                completion(
                    alerts.taskSucceeded,
                    alerts.notifySyncFailure,
                    alerts.notifyUpdateRequired,
                    alerts.conflictCount,
                    alerts.rejectedCount,
                    alerts.overspendingMessage,
                )
            }
            scope.cancel()
        }
    IosRunningSyncs.add(job)
    return IosBackgroundSyncHandle(job)
}

private suspend fun runSelectedBudgetBackgroundSync(afterAutomation: Boolean): IosBackgroundSyncAlerts {
    val database =
        try {
            iosTandemDatabase
        } catch (_: Exception) {
            null
        } ?: return IosBackgroundSyncAlerts(taskSucceeded = false)
    val credentialStore = IosDeviceCredentialStore()
    val run = BackgroundSyncRun(database, credentialStore)
    return try {
        run.sync(afterAutomation)
    } catch (_: CancellationException) {
        IosBackgroundSyncAlerts(taskSucceeded = false)
    } catch (_: IosCredentialUnavailableBeforeFirstUnlockException) {
        IosBackgroundSyncAlerts(taskSucceeded = false)
    } catch (_: EncryptedDatabaseUnavailableException) {
        IosBackgroundSyncAlerts(taskSucceeded = false)
    } catch (error: TandemApiException) {
        if (error.errorCode == INVALID_DEVICE_CREDENTIAL_ERROR_CODE) {
            run.apiClient?.let { client -> runCatching { client.forgetSession() } }
            runCatching { credentialStore.clear() }
        }
        val updateRequired = error.errorCode == BUDGET_KEY_UNSUPPORTED_ERROR
        IosBackgroundSyncAlerts(
            taskSucceeded = updateRequired,
            notifySyncFailure = run.syncRemindersEnabled && !updateRequired,
            notifyUpdateRequired = run.syncRemindersEnabled && updateRequired,
        )
    } catch (_: Exception) {
        IosBackgroundSyncAlerts(taskSucceeded = false, notifySyncFailure = run.syncRemindersEnabled)
    } finally {
        run.apiClient?.close()
    }
}

private class BackgroundSyncRun(
    private val database: TandemDatabase,
    private val credentialStore: IosDeviceCredentialStore,
) {
    var apiClient: TandemApiClient? = null
        private set
    var syncRemindersEnabled = false
        private set

    suspend fun sync(afterAutomation: Boolean): IosBackgroundSyncAlerts {
        val preferences = AppPreferencesStore(database).read().also(TrustedCertificates::restoreFrom)
        if (preferences[BACKGROUND_SYNC_ENABLED_KEY]?.toBooleanStrictOrNull() != true && !afterAutomation) return skipped()
        val policy = NotificationPolicy.read(preferences)
        syncRemindersEnabled = policy.allows(AlertKind.SYNC_FAILURE, platformMinuteOfDay())
        return syncSharedBudget(preferences, policy)
    }

    private suspend fun syncSharedBudget(
        preferences: Map<String, String>,
        policy: NotificationPolicy,
    ): IosBackgroundSyncAlerts {
        val budgetId = sharedBudgetId(preferences)?.takeUnless { ownedByAnotherServer(preferences, it) } ?: return skipped()
        val storedSession = credentialStore.read()?.takeIf { storedSessionIsActive(it, preferences) } ?: return skipped()
        val sessionClient =
            TandemApiClient(
                allowInsecurePrivateNetwork = true,
                budgetFiles =
                    app.tandemforactual.data.database
                        .IosActualBudgetFiles(),
                today = ::platformTodayIsoDate,
                writeLock = PreferenceWriteLock(database),
            )
        apiClient = sessionClient
        val budget =
            sessionClient
                .restoreBackgroundSession(storedSession)
                ?.takeIf { budgetId in it.budgetIds }
                ?.let { sessionClient.listBudgets().firstOrNull { budget -> budget.budgetId == budgetId } }
        if (budget == null) return skipped()
        val choices =
            SyncAlertChoices(
                AlertKind.OVERSPENDING in policy.enabled,
                AlertKind.NEEDS_REVIEW in policy.enabled,
                AlertKind.REJECTED_EDIT in policy.enabled,
                budget.isEncrypted,
            )
        return syncSelectedBudget(sessionClient, database, preferences, budgetId, choices)
    }
}

private suspend fun syncSelectedBudget(
    client: TandemApiClient,
    database: TandemDatabase,
    preferences: Map<String, String>,
    budgetId: String,
    choices: SyncAlertChoices,
): IosBackgroundSyncAlerts {
    val password = if (choices.encrypted) iosReadablePassword(budgetId) ?: return skipped() else null
    val budgetDatabase =
        if (password == null) {
            database
        } else {
            IosEncryptedBudgetVault().open(budgetId, password, vaultKey = null) ?: return forgetReadablePassword()
        }
    try {
        if (password != null) applySealedInbox(database, budgetDatabase, budgetId, password)
        val repository =
            LocalBudgetRepository(
                budgetDatabase,
                writeLock = PreferenceWriteLock(database),
            ) { Clock.System.now().toEpochMilliseconds() }
        val summary = syncWithBanks(client, database, budgetDatabase, repository, budgetId, password)
        val planning = BackgroundPlanningBudget(client, budgetDatabase, budgetId, password != null)
        iosBackgroundPlanningSync().run(planning, preferences, PreferenceWriteLock(database))
        postOtherDeviceChanges(database, budgetDatabase, client, preferences, budgetId, password)
        return postSyncAlerts(database, budgetDatabase, repository, preferences, budgetId, summary, choices)
    } finally {
        if (budgetDatabase !== database) budgetDatabase.close()
    }
}

/** Adds what Shortcuts, Siri and the watch sealed for the locked budget, so it syncs now instead of on the next open. */
private suspend fun applySealedInbox(
    database: TandemDatabase,
    budgetDatabase: TandemDatabase,
    budgetId: String,
    password: String,
) {
    expectedResult {
        openSealedInbox(budgetDatabase, database, IosInboxFile.forBudget(budgetId), budgetId, password, platformTodayIsoDate())
    }
}

/** A share of the roughly 30 seconds an app refresh task gets, after budget and bank sync. */
private fun iosBackgroundPlanningSync() =
    BackgroundPlanningSync(
        IosDeviceCredentialStore(SecurityIosKeychainClient(PLANNING_KEYS_KEYCHAIN)),
        webDavPassword = { IosDeviceCredentialStore(SecurityIosKeychainClient(BACKUP_WEBDAV_KEYCHAIN)).read() },
        openFolder = iosPlanningFolders.open,
        timeLimit = 10.toDuration(DurationUnit.SECONDS),
        now = { Clock.System.now().toEpochMilliseconds() },
    )

private fun skipped() = IosBackgroundSyncAlerts(taskSucceeded = true)

/** The kept password no longer opens the budget, so its password changed; reads wait until it's allowed again. */
private fun forgetReadablePassword(): IosBackgroundSyncAlerts {
    runCatching { iosBackgroundBudgetKeyStore().clear() }
    return IosBackgroundSyncAlerts(taskSucceeded = true)
}

private suspend fun syncWithBanks(
    client: TandemApiClient,
    database: TandemDatabase,
    budgetDatabase: TandemDatabase,
    repository: LocalBudgetRepository,
    budgetId: String,
    password: String?,
): BudgetSyncSummary {
    val coordinator = BudgetSyncCoordinator(repository, DirectBudgetSyncRemote(client), client.signedInErasures)
    if (password != null) client.openAheadOfSync(budgetId, password, repository)
    val sync: suspend () -> BudgetSyncSummary = {
        repository.holdingLostWithCopy(client, budgetId, password) {
            client.withExclusiveSession { coordinator.synchronize(budgetId, password) }
        }
    }
    val summary = sync()
    if (!client.claimDueBankSync(budgetId, password, AppPreferencesStore(database), Clock.System.now().toEpochMilliseconds())) {
        return summary
    }
    try {
        val keys = IosDeviceCredentialStore(SecurityIosKeychainClient(PLANNING_KEYS_KEYCHAIN))
        client.runBudgetBankSync(budgetId, password, BankSyncSignFlips.read(budgetDatabase, keys, budgetId))
    } catch (_: TandemApiException) {
    }
    return sync()
}

private suspend fun postOtherDeviceChanges(
    database: TandemDatabase,
    budgetDatabase: TandemDatabase,
    client: TandemApiClient,
    preferences: Map<String, String>,
    budgetId: String,
    password: String?,
) {
    val policy = NotificationPolicy.read(preferences)
    if (!policy.allows(AlertKind.OTHER_DEVICE_CHANGES, platformMinuteOfDay())) return
    val keys = IosDeviceCredentialStore(SecurityIosKeychainClient(PLANNING_KEYS_KEYCHAIN))
    OtherDeviceChangeNotices.alert(database, budgetDatabase, keys, client, budgetId, password)?.let {
        postIosLocalAlert(policy.forBudget(it, password != null))
    }
}

private class SyncAlertChoices(
    val overspending: Boolean,
    val conflicts: Boolean,
    val rejected: Boolean,
    val encrypted: Boolean,
)

private suspend fun postSyncAlerts(
    database: TandemDatabase,
    budgetDatabase: TandemDatabase,
    repository: LocalBudgetRepository,
    preferences: Map<String, String>,
    budgetId: String,
    summary: BudgetSyncSummary,
    choices: SyncAlertChoices,
): IosBackgroundSyncAlerts {
    val policy = NotificationPolicy.read(preferences)
    val overspending =
        if (choices.overspending) {
            val month = monthIdOf(platformTodayIsoDate())
            val message = overspendingAlert(repository, AppPreferencesStore(database), budgetId, month, policy::shownName)
            policy.overspendingForBudget(message, choices.encrypted)
        } else {
            null
        }
    val minute = platformMinuteOfDay()
    val today = platformTodayIsoDate()
    val settings = repository.readBudgetDisplaySettings(budgetId)
    val format = { minor: Long -> formatCurrency(minor, settings) }
    val store = AppPreferencesStore(database)
    val post = { alert: LocalAlert -> postIosLocalAlert(policy.forBudget(alert, choices.encrypted)) }
    updateIosAppIconBadge()
    if (policy.allows(AlertKind.UPCOMING_BILLS, minute)) {
        upcomingBillsAlert(repository, store, budgetId, today, policy, format)?.let(post)
    }
    if (policy.allows(AlertKind.CARD_DUE, minute)) {
        val keys = IosDeviceCredentialStore(SecurityIosKeychainClient(PLANNING_KEYS_KEYCHAIN))
        CardDueReminders.alert(database, budgetDatabase, keys, repository, budgetId, today, policy, format)?.let(post)
    }
    val planningKeys = IosDeviceCredentialStore(SecurityIosKeychainClient(PLANNING_KEYS_KEYCHAIN))
    ReceiptPhotoReminders
        .alert(database, budgetDatabase, planningKeys, budgetId, Clock.System.now().toEpochMilliseconds())
        ?.takeIf { policy.allows(AlertKind.RECEIPT_PHOTOS, minute) }
        ?.let(post)
    if (policy.allows(AlertKind.LARGE_TRANSACTION, minute)) {
        largeTransactionAlert(repository, store, budgetId, today, policy, format)?.let(post)
    }
    if (policy.allows(AlertKind.PRICE_RISE, minute)) {
        priceRiseAlert(repository, store, budgetId, today, policy, format)?.let(post)
    }
    uncategorizedAlert(repository, store, budgetId, today, policy, minute, format)?.let(post)
    if (policy.quietHours?.contains(minute) != true) ReadOnlyAlerts.afterSync(database, repository, budgetId)?.let(::postIosReadOnlyAlert)
    return if (policy.quietHours?.contains(minute) == true) {
        IosBackgroundSyncAlerts(taskSucceeded = true)
    } else {
        summary.toAlerts(choices.conflicts, choices.rejected).copy(overspendingMessage = overspending)
    }
}

private fun BudgetSyncSummary.toAlerts(
    conflictAlertsEnabled: Boolean,
    rejectedAlertsEnabled: Boolean,
): IosBackgroundSyncAlerts =
    IosBackgroundSyncAlerts(
        taskSucceeded = true,
        conflictCount = if (conflictAlertsEnabled) writesConflicted else 0,
        rejectedCount = if (rejectedAlertsEnabled) writesRejected else 0,
    )
