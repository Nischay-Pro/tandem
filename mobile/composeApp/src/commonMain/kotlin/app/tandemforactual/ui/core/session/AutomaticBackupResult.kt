package app.tandemforactual.ui.core.session

import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_photos_left_out
import app.tandemforactual.ui.generated.resources.backup_unsent_changes
import app.tandemforactual.ui.generated.resources.session_backup_problem_backup
import app.tandemforactual.ui.generated.resources.session_backup_problem_check
import app.tandemforactual.ui.generated.resources.session_backup_problem_folder
import app.tandemforactual.ui.generated.resources.session_backup_problem_needs_passphrase
import app.tandemforactual.ui.generated.resources.session_backup_problem_no_background_key
import app.tandemforactual.ui.generated.resources.session_backup_problem_no_budget
import app.tandemforactual.ui.generated.resources.session_backup_problem_no_device_copy
import app.tandemforactual.ui.generated.resources.session_backup_problem_passphrase_lost
import app.tandemforactual.ui.generated.resources.session_backup_problem_plans
import app.tandemforactual.ui.generated.resources.session_backup_problem_signed_out
import app.tandemforactual.ui.generated.resources.session_backup_problem_storage
import app.tandemforactual.ui.generated.resources.session_backup_problem_too_large
import app.tandemforactual.ui.generated.resources.session_backup_problem_webdav
import app.tandemforactual.ui.generated.resources.session_backup_problem_webdav_password
import app.tandemforactual.ui.generated.resources.session_backup_stale_note
import app.tandemforactual.ui.generated.resources.session_backup_summary_choose_destination
import app.tandemforactual.ui.generated.resources.session_backup_summary_failed
import app.tandemforactual.ui.generated.resources.session_backup_summary_folder_saved_webdav_failed
import app.tandemforactual.ui.generated.resources.session_backup_summary_folder_saved_webdav_waiting
import app.tandemforactual.ui.generated.resources.session_backup_summary_last_run
import app.tandemforactual.ui.generated.resources.session_backup_summary_last_run_in
import app.tandemforactual.ui.generated.resources.session_backup_summary_off
import app.tandemforactual.ui.generated.resources.session_backup_summary_skipped
import app.tandemforactual.ui.generated.resources.session_backup_summary_waiting_first
import app.tandemforactual.ui.generated.resources.session_backup_summary_webdav_saved_folder_failed
import app.tandemforactual.ui.generated.resources.session_backup_summary_webdav_waiting
import app.tandemforactual.ui.generated.resources.session_backup_summary_webdav_waiting_folder_failed
import app.tandemforactual.ui.generated.resources.session_backup_waiting_for_connection
import app.tandemforactual.ui.generated.resources.session_backup_waiting_for_wifi
import org.jetbrains.compose.resources.StringResource

enum class BackupDestination { FOLDER, WEBDAV }

enum class BackupProblem(
    internal val text: StringResource,
) {
    SIGNED_OUT(Res.string.session_backup_problem_signed_out),
    NO_BUDGET(Res.string.session_backup_problem_no_budget),
    NO_DEVICE_COPY(Res.string.session_backup_problem_no_device_copy),
    NO_BACKGROUND_KEY(Res.string.session_backup_problem_no_background_key),
    NEEDS_PASSPHRASE(Res.string.session_backup_problem_needs_passphrase),
    PASSPHRASE_LOST(Res.string.session_backup_problem_passphrase_lost),
    BACKUP(Res.string.session_backup_problem_backup),
    FOLDER(Res.string.session_backup_problem_folder),
    WEBDAV(Res.string.session_backup_problem_webdav),
    WEBDAV_PASSWORD(Res.string.session_backup_problem_webdav_password),
    TOO_LARGE(Res.string.session_backup_problem_too_large),
    CHECK(Res.string.session_backup_problem_check),
    STORAGE(Res.string.session_backup_problem_storage),
    PLANS(Res.string.session_backup_problem_plans),
}

/** Thrown by a backup step whose failure has a more specific reason than its destination. */
class BackupProblemException(
    val problem: BackupProblem,
) : Exception(problem.name)

/**
 * What the last automatic backup run did, saved next to [AutomaticBackupSettings.LAST_RUN]. [waiting] holds the
 * destinations whose copy is queued for the network, and [budgetSyncedAt] is set when the backup came from a copy of
 * the budget that hadn't synced for a while. [photosLeftOut] and [unsent] count what that backup doesn't hold.
 */
data class AutomaticBackupResult(
    val outcome: Outcome,
    val problem: BackupProblem? = null,
    val savedTo: Set<BackupDestination> = emptySet(),
    val waiting: Set<BackupDestination> = emptySet(),
    val budgetSyncedAt: Long? = null,
    val photosLeftOut: Int = 0,
    val unsent: Int = 0,
) {
    enum class Outcome { SAVED, SKIPPED, FAILED }

    /** Whether trying again soon can help; a lost folder, a WebDAV password or a signed-out device need the person first. */
    val retryLater: Boolean get() = outcome == Outcome.FAILED && problem == BackupProblem.BACKUP

    fun encode(): String =
        listOf(
            outcome.name,
            savedTo.encode(),
            problem?.name.orEmpty(),
            waiting.encode(),
            budgetSyncedAt?.toString().orEmpty(),
            photosLeftOut.toString(),
            unsent.toString(),
        ).joinToString(";")

    /**
     * The preferences to write for this run. The last-run time moves only when a destination has the backup; the
     * last-made time and the [destination] it went to also move when a copy is queued, so the schedule doesn't make
     * another while it waits but does as soon as backups go somewhere else.
     */
    fun preferences(
        now: Long,
        destination: String? = null,
    ): Map<String, String> {
        val made = savedTo.isNotEmpty() || waiting.isNotEmpty()
        return mapOf(KEY to encode()) +
            (if (savedTo.isEmpty()) emptyMap() else mapOf(AutomaticBackupSettings.LAST_RUN to now.toString())) +
            (if (made) mapOf(AutomaticBackupSettings.LAST_MADE to now.toString()) else emptyMap()) +
            destination?.takeIf { made }?.let { mapOf(AutomaticBackupSettings.LAST_DESTINATION to it) }.orEmpty()
    }

    /** This run once the queued WebDAV copy has been uploaded. */
    fun uploaded(): AutomaticBackupResult =
        copy(
            outcome = Outcome.SAVED,
            problem = problem?.takeUnless { it == BackupProblem.WEBDAV || it == BackupProblem.WEBDAV_PASSWORD },
            savedTo = savedTo + BackupDestination.WEBDAV,
            waiting = waiting - BackupDestination.WEBDAV,
        )

    /** This run once the queued WebDAV upload has failed with [reason]. */
    fun uploadFailed(reason: BackupProblem): AutomaticBackupResult =
        copy(
            outcome = if (savedTo.isEmpty()) Outcome.FAILED else Outcome.SAVED,
            problem = reason,
            waiting = waiting - BackupDestination.WEBDAV,
        )

    companion object {
        const val KEY = "internal:auto-backup-last-result"

        /** What a background check writes, so a page showing it can follow along. */
        val STATUS_KEYS =
            listOf(
                KEY,
                AutomaticBackupSettings.LAST_RUN,
                AutomaticBackupSettings.LAST_MADE,
                AutomaticBackupSettings.LAST_DESTINATION,
            )
        private const val WAITING_FIELD = 3
        private const val SYNCED_AT_FIELD = 4
        private const val PHOTOS_FIELD = 5
        private const val UNSENT_FIELD = 6

        fun skipped(problem: BackupProblem) = AutomaticBackupResult(Outcome.SKIPPED, problem)

        fun failed(problem: BackupProblem) = AutomaticBackupResult(Outcome.FAILED, problem)

        fun decode(value: String?): AutomaticBackupResult? =
            runCatching {
                val parts = value!!.split(";")
                AutomaticBackupResult(
                    Outcome.valueOf(parts[0]),
                    parts[2].takeIf(String::isNotEmpty)?.let(BackupProblem::valueOf),
                    destinations(parts[1]),
                    destinations(parts.getOrElse(WAITING_FIELD) { "" }),
                    parts.getOrNull(SYNCED_AT_FIELD)?.toLongOrNull(),
                    parts.getOrNull(PHOTOS_FIELD)?.toIntOrNull() ?: 0,
                    parts.getOrNull(UNSENT_FIELD)?.toIntOrNull() ?: 0,
                )
            }.getOrNull()

        /**
         * Saves to the folder now and queues the WebDAV upload for the network "Back up using" allows; a failure in
         * one doesn't stop the other.
         */
        suspend fun deliver(
            toFolder: (suspend () -> Unit)?,
            queueWebDav: (suspend () -> Unit)?,
            budgetSyncedAt: Long? = null,
        ): AutomaticBackupResult {
            val saved = mutableSetOf<BackupDestination>()
            val waiting = mutableSetOf<BackupDestination>()
            val problems = mutableListOf<BackupProblem>()
            listOf(BackupDestination.FOLDER to toFolder, BackupDestination.WEBDAV to queueWebDav).forEach { (destination, step) ->
                step ?: return@forEach
                val problem = deliveryProblem(destination, step)
                when {
                    problem != null -> problems += problem
                    destination == BackupDestination.WEBDAV -> waiting += destination
                    else -> saved += destination
                }
            }
            val outcome = if (saved.isEmpty() && waiting.isEmpty()) Outcome.FAILED else Outcome.SAVED
            return AutomaticBackupResult(outcome, problems.firstOrNull(), saved, waiting, budgetSyncedAt)
        }

        private suspend fun deliveryProblem(
            destination: BackupDestination,
            step: suspend () -> Unit,
        ): BackupProblem? =
            try {
                recoverExpected({
                    step()
                    null
                }) { BackupProblem.valueOf(destination.name) }
            } catch (error: BackupProblemException) {
                error.problem
            }

        private fun destinations(value: String): Set<BackupDestination> =
            value
                .split(",")
                .filter(String::isNotEmpty)
                .map(BackupDestination::valueOf)
                .toSet()
    }
}

private fun Set<BackupDestination>.encode() = joinToString(",") { it.name }

/** The card's one-line summary of automatic backups. */
internal fun automaticBackupSummary(
    settings: AutomaticBackupSettings,
    lastRun: String?,
    result: AutomaticBackupResult?,
): UiText =
    when {
        !settings.enabled -> {
            uiText(Res.string.session_backup_summary_off)
        }

        settings.folder == null && settings.webDavUrl == null -> {
            uiText(Res.string.session_backup_summary_choose_destination)
        }

        else -> {
            result?.let { resultSummary(settings, it) } ?: lastRunSummary(settings, lastRun, result)
        }
    }

private fun resultSummary(
    settings: AutomaticBackupSettings,
    result: AutomaticBackupResult,
): UiText? {
    val problem = result.problem
    return when {
        result.outcome == AutomaticBackupResult.Outcome.SKIPPED && problem != null -> {
            uiText(Res.string.session_backup_summary_skipped, uiText(problem.text))
        }

        result.outcome == AutomaticBackupResult.Outcome.FAILED && problem != null -> {
            uiText(Res.string.session_backup_summary_failed, uiText(problem.text))
        }

        BackupDestination.WEBDAV in result.waiting -> {
            webDavWaitingSummary(settings, result)
        }

        result.outcome == AutomaticBackupResult.Outcome.SAVED && problem != null -> {
            if (BackupDestination.FOLDER in result.savedTo) {
                uiText(Res.string.session_backup_summary_folder_saved_webdav_failed)
            } else {
                uiText(Res.string.session_backup_summary_webdav_saved_folder_failed)
            }
        }

        else -> {
            null
        }
    }
}

private fun webDavWaitingSummary(
    settings: AutomaticBackupSettings,
    result: AutomaticBackupResult,
): UiText {
    val waitingFor =
        if (settings.network == SyncNetwork.WIFI) {
            uiText(Res.string.session_backup_waiting_for_wifi)
        } else {
            uiText(Res.string.session_backup_waiting_for_connection)
        }
    return when {
        BackupDestination.FOLDER in result.savedTo -> {
            uiText(Res.string.session_backup_summary_folder_saved_webdav_waiting, waitingFor)
        }

        result.problem != null -> {
            uiText(Res.string.session_backup_summary_webdav_waiting_folder_failed, waitingFor)
        }

        else -> {
            uiText(Res.string.session_backup_summary_webdav_waiting, waitingFor)
        }
    }
}

private fun lastRunSummary(
    settings: AutomaticBackupSettings,
    lastRun: String?,
    result: AutomaticBackupResult?,
): UiText =
    if (lastRun != null) {
        savedPlace(settings, result)?.let { uiText(Res.string.session_backup_summary_last_run_in, lastRun, it) }
            ?: uiText(Res.string.session_backup_summary_last_run, lastRun)
    } else {
        uiText(Res.string.session_backup_summary_waiting_first)
    }

/** Where the last backup went, by the folder's name or the WebDAV server's host, when it's known. */
internal fun savedPlace(
    settings: AutomaticBackupSettings,
    result: AutomaticBackupResult?,
): String? {
    val saved = result?.savedTo.orEmpty()
    return when {
        BackupDestination.FOLDER in saved -> {
            settings.folderLabel?.takeIf { it.isNotBlank() }
        }

        BackupDestination.WEBDAV in saved -> {
            settings.webDavUrl
                ?.substringAfter("://")
                ?.substringBefore('/')
                ?.takeIf { it.isNotBlank() }
        }

        else -> {
            null
        }
    }
}

/** Says the last backup came from the budget as it last synced, when the device's copy hadn't synced for a while. */
internal fun staleBackupNote(
    result: AutomaticBackupResult?,
    format: (Long) -> String,
): UiText? {
    if (result?.outcome != AutomaticBackupResult.Outcome.SAVED) return null
    val syncedAt = result.budgetSyncedAt ?: return null
    return uiText(Res.string.session_backup_stale_note, format(syncedAt))
}

/** What a backup doesn't hold, one sentence each. */
internal fun backupGaps(
    photosLeftOut: Int,
    unsent: Int,
): List<UiText> =
    listOfNotNull(
        photosLeftOut.takeIf { it > 0 }?.let { pluralUiText(Res.plurals.backup_photos_left_out, it, formatInteger(it)) },
        unsent.takeIf { it > 0 }?.let { pluralUiText(Res.plurals.backup_unsent_changes, it, formatInteger(it)) },
    )
