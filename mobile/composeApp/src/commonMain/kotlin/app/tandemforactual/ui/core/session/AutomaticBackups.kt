package app.tandemforactual.ui.core.session

import androidx.compose.runtime.staticCompositionLocalOf
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.api.client.budgetBackup
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.BackupArchive
import app.tandemforactual.data.planning.BuiltBackup
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.ReceiptPhotos
import app.tandemforactual.data.planning.backupPhotos
import app.tandemforactual.data.store.ReadingOnly
import app.tandemforactual.ui.core.BUDGET_ID_FIELD
import app.tandemforactual.ui.core.BYTE_MASK
import app.tandemforactual.ui.core.FORMAT_FIELD
import app.tandemforactual.ui.core.HEX_RADIX
import app.tandemforactual.ui.core.ID_FIELD
import app.tandemforactual.ui.core.MILLIS_PER_DAY
import app.tandemforactual.ui.core.MILLIS_PER_HOUR
import app.tandemforactual.ui.core.TYPE_FIELD
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Where the device keeps backup secrets: the passphrase that seals backups, and the WebDAV password. */
class BackupSecrets(
    val passphrase: DeviceCredentialStore,
    val webDavPassword: DeviceCredentialStore,
) {
    /** Whether backups are sealed; a stored passphrase that can't be read still counts, so the card never says Off. */
    fun hasPassphrase(): Boolean = runCatching { passphrase.read() != null }.getOrDefault(true)

    /** Saves the passphrase, or removes it when null; false when the device couldn't. */
    fun setPassphrase(value: String?): Boolean =
        runCatching { if (value == null) passphrase.clear() else passphrase.write(value) }.isSuccess

    /** Saves the WebDAV password; false when the device couldn't. */
    fun setWebDavPassword(value: String): Boolean = runCatching { webDavPassword.write(value) }.isSuccess
}

/** The platform's [BackupSecrets]; without them backups stay plain and WebDAV can't be set up. */
val LocalBackupSecrets = staticCompositionLocalOf<BackupSecrets?> { null }

/** Automatic backup choices, saved with the app's settings so a background task can read them. */
data class AutomaticBackupSettings(
    val enabled: Boolean = false,
    val intervalHours: Int = 24,
    val network: SyncNetwork = SyncNetwork.WIFI,
    val keep: Int = 7,
    val folder: String? = null,
    val folderLabel: String? = null,
    val webDavUrl: String? = null,
    val webDavUser: String? = null,
) {
    /** Where backups go, as one value; null while there's no folder or WebDAV to go to. */
    val destination: String?
        get() = listOfNotNull(folder, webDavUrl).joinToString("|").ifEmpty { null }

    fun toPreferences(): Map<String, String> =
        mapOf(
            ENABLED to enabled.toString(),
            INTERVAL to intervalHours.toString(),
            NETWORK to network.name,
            KEEP to keep.toString(),
            FOLDER to folder.orEmpty(),
            FOLDER_LABEL to folderLabel.orEmpty(),
            WEBDAV_URL to webDavUrl.orEmpty(),
            WEBDAV_USER to webDavUser.orEmpty(),
        )

    companion object {
        const val ENABLED = "autoBackupEnabled"
        const val INTERVAL = "autoBackupIntervalHours"
        const val NETWORK = "autoBackupNetwork"
        const val KEEP = "autoBackupKeep"
        const val FOLDER = "autoBackupFolder"
        const val FOLDER_LABEL = "autoBackupFolderLabel"
        const val WEBDAV_URL = "autoBackupWebDavUrl"
        const val WEBDAV_USER = "autoBackupWebDavUser"
        const val LAST_RUN = "internal:auto-backup-last-run"
        const val LAST_MADE = "internal:auto-backup-last-made"
        const val LAST_DESTINATION = "internal:auto-backup-last-destination"

        fun from(preferences: Map<String, String>): AutomaticBackupSettings {
            val defaults = AutomaticBackupSettings()
            return AutomaticBackupSettings(
                enabled = preferences[ENABLED]?.toBooleanStrictOrNull() ?: defaults.enabled,
                intervalHours = preferences[INTERVAL]?.toIntOrNull()?.takeIf { it > 0 } ?: defaults.intervalHours,
                network = SyncNetwork.entries.firstOrNull { it.name == preferences[NETWORK] } ?: defaults.network,
                keep = preferences[KEEP]?.toIntOrNull()?.takeIf { it > 0 } ?: defaults.keep,
                folder = preferences[FOLDER]?.takeIf(String::isNotBlank),
                folderLabel = preferences[FOLDER_LABEL]?.takeIf(String::isNotBlank),
                webDavUrl = preferences[WEBDAV_URL]?.takeIf(String::isNotBlank),
                webDavUser = preferences[WEBDAV_USER]?.takeIf(String::isNotBlank),
            )
        }
    }
}

object AutomaticBackups {
    const val FILE_PREFIX = "tandem-backup-"

    /** How long the device's copy can go without syncing before a backup's status says when it last synced. */
    const val STALE_AFTER_MILLIS = MILLIS_PER_DAY

    /**
     * Whether a backup is due: switched on, with a folder or WebDAV to go to, and either the interval has passed since
     * the last one was made or it went somewhere other than where backups go now.
     */
    fun due(
        settings: AutomaticBackupSettings,
        lastRun: Long?,
        now: Long,
        lastDestination: String? = settings.destination,
    ): Boolean =
        settings.enabled &&
            settings.destination != null &&
            (lastRun == null || lastDestination != settings.destination || now - lastRun >= settings.intervalHours * MILLIS_PER_HOUR)

    /** When the next backup is due after one at [lastRun], or null while none is coming or none was made yet. */
    fun nextDue(
        settings: AutomaticBackupSettings,
        lastRun: Long?,
    ): Long? = lastRun?.takeIf { settings.enabled && settings.destination != null }?.plus(settings.intervalHours * MILLIS_PER_HOUR)

    /** When the device's copy last synced, if that was long enough before [now] for the status to mention it. */
    fun staleSince(
        lastSyncedAt: Long?,
        now: Long,
    ): Long? = lastSyncedAt?.takeIf { now - it >= STALE_AFTER_MILLIS }

    /** Whether automatic backups of this budget can't run until a backup passphrase is set. */
    fun needsPassphrase(
        budgetEncrypted: Boolean,
        hasPassphrase: Boolean,
    ): Boolean = budgetEncrypted && !hasPassphrase

    /** Whether a backup may be written: an end-to-end encrypted budget's backup only ever leaves the app sealed. */
    fun mayWrite(
        budgetEncrypted: Boolean,
        sealed: Boolean,
    ): Boolean = sealed || !budgetEncrypted

    const val PARTIAL_SUFFIX = ".partial"
    private const val SLUG_LENGTH = 40
    private const val FNV_OFFSET_BASIS = 0x811c9dc5
    private const val FNV_PRIME = 0x01000193
    private const val HASH_HEX_DIGITS = 8

    /**
     * `tandem-backup-household-<budget-id-hash>-2026-11-24-0930.zip`; sealed backups aren't zips, so they get their own
     * extension. The ID hash keeps two budgets with the same name in separate files.
     */
    fun fileName(
        budgetName: String,
        budgetId: String,
        stamp: String,
        sealed: Boolean,
    ): String = "$FILE_PREFIX${stem(budgetName, budgetId)}-$stamp.${if (sealed) "tandembackup" else "zip"}"

    /**
     * This budget's ID-scoped backups, under any name it has had, beyond the newest [keep], plus its partial copies.
     * [written], the backup just made, is one of those kept. Ones dated after it stay too: a clock differs, on this
     * device or another, so their age can't be told.
     */
    fun toDelete(
        names: List<String>,
        budgetId: String,
        keep: Int,
        written: String,
    ): List<String> {
        // Only files named with this budget's ID are trimmed; anything else in the folder is left untouched.
        val backup =
            Regex(
                """${Regex.escape(FILE_PREFIX)}[a-z0-9-]+-${shortHash(budgetId)}-(\d{4}-\d{2}-\d{2}-\d{4}(?:-\d+)?)\.(zip|tandembackup)""",
            )
        val made =
            backup
                .matchEntire(written)
                ?.groupValues
                ?.get(1)
                .orEmpty()
        val finished =
            names
                .mapNotNull { name -> backup.matchEntire(name)?.let { name to it.groupValues[1] } }
                .filter { (name, stamp) -> name != written && stamp <= made }
                .sortedByDescending { it.second }
                .drop((keep - 1).coerceAtLeast(0))
                .map { it.first }
        val partial = names.filter { it.endsWith(PARTIAL_SUFFIX) && backup.matches(it.removeSuffix(PARTIAL_SUFFIX)) }
        return finished + partial
    }

    /** Writes [name] under a partial name first and renames it once complete; a failure removes the partial copy. */
    suspend fun saveCompletely(
        name: String,
        write: suspend (String) -> Unit,
        rename: suspend (from: String, to: String) -> Unit,
        delete: suspend (String) -> Unit,
    ) {
        val partial = name + PARTIAL_SUFFIX
        var complete = false
        try {
            write(partial)
            rename(partial, name)
            complete = true
        } finally {
            if (!complete) withContext(NonCancellable) { runCatching { delete(partial) } }
        }
    }

    private fun stem(
        budgetName: String,
        budgetId: String,
    ): String {
        val slug =
            budgetName
                .lowercase()
                .replace(Regex("[^a-z0-9]+"), "-")
                .trim('-')
                .ifEmpty { "budget" }
        val readableName = if (slug.length <= SLUG_LENGTH) slug else slug.take(SLUG_LENGTH).trimEnd('-')
        return "$readableName-${shortHash(budgetId)}"
    }

    private fun shortHash(value: String): String {
        var hash = FNV_OFFSET_BASIS.toInt()
        value.encodeToByteArray().forEach { hash = (hash xor (it.toInt() and BYTE_MASK)) * FNV_PRIME }
        return hash.toUInt().toString(HEX_RADIX).padStart(HASH_HEX_DIGITS, '0')
    }

    /**
     * A whole-budget backup made outside a running app session from the device's copy, without reaching Actual: the
     * budget from [client] and the planning records this device can open with its keys in [planningKeys].
     */
    suspend fun build(
        client: TandemApiClient,
        planningDatabase: TandemDatabase,
        planningKeys: DeviceCredentialStore?,
        budgetId: String,
        encryptionPassword: String?,
        budgetName: String,
        passphrase: String?,
        planningInputs: JsonObject? = null,
        now: () -> Long,
    ): BuiltBackup {
        val store =
            PlanningKeyring(planningKeys).existingKey(budgetId)?.let {
                PlanningStore(
                    planningDatabase.planningRecordDao(),
                    budgetId,
                    PlanningCipher(it),
                    writeLock = ReadingOnly,
                    now = now,
                )
            }
        // Plans there are no key for would be left out without a word, and older backups that hold them deleted.
        if (store == null && planningDatabase.planningRecordDao().liveBut(budgetId, ReceiptPhotos.PART_TYPE).isNotEmpty()) {
            throw BackupProblemException(BackupProblem.PLANS)
        }
        val records = store?.backupRecords()
        val planning =
            planningBackupJson(records.orEmpty(), PlanningBackupSource(budgetId, budgetName, platformTodayIsoDate()), planningInputs)
                .takeIf { records != null || planningInputs != null }
        return client.budgetBackup(
            budgetId,
            encryptionPassword,
            budgetName,
            planning,
            passphrase,
            download = false,
            photos = store?.backupPhotos(records.orEmpty()).orEmpty(),
        )
    }
}

/** The budget a planning backup was made from, and the day it was made. */
internal data class PlanningBackupSource(
    val budgetId: String,
    val budgetName: String,
    val createdOn: String,
)

/** The planning backup format, shared by manual planning backups and whole-budget backups. */
internal fun planningBackupJson(
    records: List<Triple<String, String, kotlinx.serialization.json.JsonObject>>,
    source: PlanningBackupSource,
    inputs: JsonObject? = null,
): String =
    buildJsonObject {
        put(FORMAT_FIELD, PLANNING_BACKUP_FORMAT)
        put("version", BackupArchive.PLANNING_VERSION)
        put(BUDGET_ID_FIELD, source.budgetId)
        put("budgetName", source.budgetName)
        put("createdOn", source.createdOn)
        inputs?.let { put(BackupArchive.INPUTS_FIELD, it) }
        put(
            "records",
            JsonArray(
                records.map { (id, type, body) ->
                    buildJsonObject {
                        put(ID_FIELD, id)
                        put(TYPE_FIELD, type)
                        put("body", body)
                    }
                },
            ),
        )
    }.toString()

internal const val PLANNING_BACKUP_FORMAT = "tandem-planning-backup"

/** [name], or the next numbered one when a backup or partial copy already has it. */
internal fun unusedBackupName(
    name: String,
    names: List<String>,
): String {
    val stem = name.substringBeforeLast('.')
    val extension = name.substringAfterLast('.')
    val numbered = Regex("""${Regex.escape(stem)}(?:-(\d+))?\.$extension(?:${Regex.escape(AutomaticBackups.PARTIAL_SUFFIX)})?""")
    val taken = names.mapNotNull { numbered.matchEntire(it)?.let { match -> match.groupValues[1].toIntOrNull() ?: 1 } }
    return taken.maxOrNull()?.let { "$stem-${it + 1}.$extension" } ?: name
}
