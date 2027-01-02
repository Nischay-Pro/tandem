package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BACKUP_NO_STORAGE_ERROR
import app.tandemforactual.api.client.BACKUP_TOO_LARGE_ERROR
import app.tandemforactual.api.client.BACKUP_UNREADABLE_ERROR
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.api.client.storedCopyEncrypted
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.BudgetBackupFile
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.ReadingOnly
import app.tandemforactual.data.store.budgetErasures
import app.tandemforactual.data.store.sharedBudgetId
import app.tandemforactual.data.store.stopIfErasedSince
import app.tandemforactual.ui.core.SELECTED_BUDGET_ENCRYPTED_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_KEY
import app.tandemforactual.ui.core.state.PLANNING_INPUTS_KEY
import app.tandemforactual.ui.core.state.savedPlanningInputsJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

/** A folder automatic backups are saved in, as the platform reaches it. */
interface BackupFolderAccess {
    /** Saves [bytes] as [name], replacing nothing until the whole file is written. */
    suspend fun save(
        name: String,
        bytes: ByteArray,
    )

    fun names(): List<String>

    /** Whether the file [name] now reads back as exactly [bytes]. */
    fun holds(
        name: String,
        bytes: ByteArray,
    ): Boolean

    fun delete(name: String)
}

/** What one automatic backup needs from the platform it runs on. */
interface AutomaticBackupPlatform {
    /** The signed-in session to reach the device's copy, or null when signed out. */
    fun storedSession(): String?

    /** The encrypted budget's password kept for background work, or null when there is none for [budgetId]. */
    fun backgroundPassword(budgetId: String): String?

    /** The passphrase that seals backups, or null when backups stay plain. */
    fun passphrase(): String?

    fun planningKeys(): DeviceCredentialStore

    fun apiClient(): TandemApiClient

    /** Opens an encrypted budget's vault for its planning records, or null when it can't be opened. */
    suspend fun openVault(
        budgetId: String,
        password: String,
    ): TandemDatabase?

    /** Whether [budgetId] has a vault, which then has to open for its plans to be backed up. */
    fun hasVault(budgetId: String): Boolean = false

    /** The folder [location] names, as stored in [AutomaticBackupSettings.folder]. */
    fun folder(location: String): BackupFolderAccess

    /** Queues the WebDAV copy of [bytes], saved as [name]; null when this platform has no WebDAV uploads. */
    val queueWebDav: (suspend (name: String, budgetId: String, budgetName: String, bytes: ByteArray) -> Unit)?

    /** Forgets a queued WebDAV copy once WebDAV is turned off. */
    fun clearWebDav() {}

    /** The local time as `yyyy-MM-dd-HHmm`, for the backup's file name. */
    fun stamp(): String

    fun progress(percent: Int) {}
}

internal data class BackupBudget(
    val id: String,
    val name: String,
    val encrypted: Boolean,
    val planningInputs: JsonObject? = null,
)

/**
 * Makes the automatic backup when one is due, from the device's copy without reaching Actual, and records how it went.
 * Returns null when no backup was due.
 */
suspend fun runAutomaticBackup(
    database: TandemDatabase,
    platform: AutomaticBackupPlatform,
    now: Long,
): AutomaticBackupResult? =
    backupLock.withLock {
        val store = AppPreferencesStore(database)
        try {
            val preferences = store.read()
            val settings = AutomaticBackupSettings.from(preferences)
            val lastMade =
                listOf(AutomaticBackupSettings.LAST_RUN, AutomaticBackupSettings.LAST_MADE)
                    .mapNotNull { preferences[it]?.toLongOrNull() }
                    .maxOrNull()
            val lastDestination = preferences[AutomaticBackupSettings.LAST_DESTINATION] ?: settings.destination
            if (!AutomaticBackups.due(settings, lastMade, now, lastDestination)) return@withLock null
            val result = attempt(settings, preferences, database, platform, now)
            withContext(NonCancellable) { record(store, result, now, settings.destination) }
            result
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            AutomaticBackupResult.failed(BackupProblem.BACKUP).also { result -> runCatching { record(store, result, now, null) } }
        }
    }

/** One backup at a time in this process, so a periodic and a one-time check never save the same file twice. */
private val backupLock = Mutex()

private suspend fun record(
    store: AppPreferencesStore,
    result: AutomaticBackupResult,
    now: Long,
    destination: String?,
) = result.preferences(now, destination).forEach { (name, value) -> store.putValue(name, value) }

private suspend fun attempt(
    settings: AutomaticBackupSettings,
    preferences: Map<String, String>,
    database: TandemDatabase,
    platform: AutomaticBackupPlatform,
    now: Long,
): AutomaticBackupResult {
    val budgetId =
        sharedBudgetId(preferences) ?: return AutomaticBackupResult.skipped(BackupProblem.NO_BUDGET)
    val storedSession = platform.storedSession() ?: return AutomaticBackupResult.skipped(BackupProblem.SIGNED_OUT)
    val name = preferences[SELECTED_BUDGET_KEY]?.takeIf { it.isNotBlank() } ?: "Budget"
    val budget =
        BackupBudget(
            budgetId,
            name,
            preferences[SELECTED_BUDGET_ENCRYPTED_KEY]?.toBooleanStrictOrNull() == true,
            savedPlanningInputsJson(preferences[PLANNING_INPUTS_KEY], budgetId),
        )
    val client = platform.apiClient()
    return try {
        attemptWith(client, settings, budget, storedSession, database, platform, now)
    } finally {
        client.close()
    }
}

private suspend fun attemptWith(
    client: TandemApiClient,
    settings: AutomaticBackupSettings,
    selected: BackupBudget,
    storedSession: String,
    database: TandemDatabase,
    platform: AutomaticBackupPlatform,
    now: Long,
): AutomaticBackupResult {
    platform.progress(0)
    client.restoreStoredSession(storedSession)
    return when (val preparation = prepare(client, selected, platform)) {
        is BackupPreparation.Skip -> AutomaticBackupResult.skipped(preparation.problem)
        is BackupPreparation.Ready -> buildAndDeliver(client, settings, preparation, database, platform, now)
    }
}

private sealed interface BackupPreparation {
    class Ready(
        val budget: BackupBudget,
        val password: String?,
        val passphrase: String?,
        val began: Int,
    ) : BackupPreparation

    class Skip(
        val problem: BackupProblem,
    ) : BackupPreparation
}

private suspend fun prepare(
    client: TandemApiClient,
    selected: BackupBudget,
    platform: AutomaticBackupPlatform,
): BackupPreparation {
    val began = budgetErasures.value
    val copyEncrypted = client.storedCopyEncrypted(selected.id) ?: return BackupPreparation.Skip(BackupProblem.NO_DEVICE_COPY)
    val budget = selected.copy(encrypted = selected.encrypted || copyEncrypted)
    val password =
        if (budget.encrypted) {
            platform.backgroundPassword(budget.id) ?: return BackupPreparation.Skip(BackupProblem.NO_BACKGROUND_KEY)
        } else {
            null
        }
    val passphrase =
        try {
            platform.passphrase()
        } catch (_: LostDeviceCredentialException) {
            return BackupPreparation.Skip(BackupProblem.PASSPHRASE_LOST)
        }
    return if (AutomaticBackups.needsPassphrase(budget.encrypted, passphrase != null)) {
        BackupPreparation.Skip(BackupProblem.NEEDS_PASSPHRASE)
    } else {
        BackupPreparation.Ready(budget, password, passphrase, began)
    }
}

private suspend fun buildAndDeliver(
    client: TandemApiClient,
    settings: AutomaticBackupSettings,
    ready: BackupPreparation.Ready,
    database: TandemDatabase,
    platform: AutomaticBackupPlatform,
    now: Long,
): AutomaticBackupResult {
    platform.progress(PROGRESS_BUILDING)
    return try {
        val built = backup(database, client, platform, ready.budget, ready.password, ready.passphrase)
        if (!AutomaticBackups.mayWrite(ready.budget.encrypted, BudgetBackupFile.isSealed(built.bytes))) {
            AutomaticBackupResult.skipped(BackupProblem.NEEDS_PASSPHRASE)
        } else {
            platform.progress(PROGRESS_SAVING)
            stopIfErasedSince(ready.began)
            deliver(settings, ready.budget, built.bytes, AutomaticBackups.staleSince(built.syncedAt, now), platform)
                .copy(photosLeftOut = built.photosLeftOut, unsent = built.unsent)
                .also { platform.progress(PROGRESS_DONE) }
        }
    } catch (error: TandemApiException) {
        notMade(error.errorCode) ?: throw error
    } catch (error: BackupProblemException) {
        AutomaticBackupResult.failed(error.problem)
    }
}

/** What a run that couldn't make the backup reports for [code], or null when the code isn't one it names. */
private fun notMade(code: String): AutomaticBackupResult? =
    when (code) {
        "no_device_copy" -> AutomaticBackupResult.skipped(BackupProblem.NO_DEVICE_COPY)
        BACKUP_TOO_LARGE_ERROR -> AutomaticBackupResult.failed(BackupProblem.TOO_LARGE)
        BACKUP_UNREADABLE_ERROR -> AutomaticBackupResult.failed(BackupProblem.CHECK)
        BACKUP_NO_STORAGE_ERROR -> AutomaticBackupResult.failed(BackupProblem.STORAGE)
        else -> null
    }

internal class MadeFromCopy(
    val bytes: ByteArray,
    val photosLeftOut: Int,
    val unsent: Int,
    val syncedAt: Long?,
)

/**
 * The backup from the device's copy, with planning records from the encrypted budget's vault when the budget has one,
 * and when the copy last synced.
 */
internal suspend fun backup(
    database: TandemDatabase,
    client: TandemApiClient,
    platform: AutomaticBackupPlatform,
    budget: BackupBudget,
    password: String?,
    passphrase: String?,
): MadeFromCopy {
    val vault = password?.let { platform.openVault(budget.id, it) }
    if (password != null && vault == null && platform.hasVault(budget.id)) {
        throw BackupProblemException(BackupProblem.PLANS)
    }
    try {
        val source = vault ?: database
        val built =
            AutomaticBackups.build(
                client,
                source,
                platform.planningKeys(),
                budget.id,
                password,
                budget.name,
                passphrase,
                budget.planningInputs,
            ) {
                kotlin.time.Clock.System
                    .now()
                    .toEpochMilliseconds()
            }
        val syncedAt = runCatching { source.budgetSyncStateDao().find(budget.id)?.lastSyncedAtEpochMs }.getOrNull()
        val stores = listOfNotNull(database, vault).map { LocalBudgetRepository(it, writeLock = ReadingOnly) { 0L } }
        return MadeFromCopy(built.bytes, built.photosLeftOut, unsyncedWriteCount(stores, budget.id), syncedAt)
    } finally {
        vault?.close()
    }
}

/** Saves the backup to the folder, trimming old copies, and queues the WebDAV copy. */
internal suspend fun deliver(
    settings: AutomaticBackupSettings,
    budget: BackupBudget,
    bytes: ByteArray,
    staleSince: Long?,
    platform: AutomaticBackupPlatform,
): AutomaticBackupResult {
    var name = AutomaticBackups.fileName(budget.name, budget.id, platform.stamp(), BudgetBackupFile.isSealed(bytes))
    if (settings.webDavUrl == null) platform.clearWebDav()
    val queue = platform.queueWebDav
    return AutomaticBackupResult.deliver(
        toFolder =
            settings.folder?.let { location ->
                {
                    platform.folder(location).apply {
                        // Never over an earlier backup of the same minute, which is good until this one is checked.
                        name = unusedBackupName(name, names())
                        save(name, bytes)
                        // Older backups go only once the new one is known to be readable.
                        if (!holds(name, bytes)) {
                            delete(name)
                            throw BackupProblemException(BackupProblem.CHECK)
                        }
                        AutomaticBackups.toDelete(names(), budget.id, settings.keep, name).forEach(::delete)
                    }
                    platform.progress(PROGRESS_SAVED)
                }
            },
        queueWebDav = if (settings.webDavUrl != null && queue != null) ({ queue(name, budget.id, budget.name, bytes) }) else null,
        budgetSyncedAt = staleSince,
    )
}

private const val PROGRESS_BUILDING = 25
private const val PROGRESS_SAVING = 70
private const val PROGRESS_SAVED = 85
private const val PROGRESS_DONE = 100
