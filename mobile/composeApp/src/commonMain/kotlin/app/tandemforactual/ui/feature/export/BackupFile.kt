package app.tandemforactual.ui.feature.export

import app.tandemforactual.api.client.budgetBackup
import app.tandemforactual.data.planning.OpenedBackup
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.platformFormatDateAtEpochMilliseconds
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.PlanningBackupSource
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planningBackupJson
import app.tandemforactual.ui.core.session.unsentChangeCount
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.toJson
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_check_budget
import app.tandemforactual.ui.generated.resources.backup_check_budget_and
import app.tandemforactual.ui.generated.resources.backup_check_extras
import app.tandemforactual.ui.generated.resources.backup_check_from_named
import app.tandemforactual.ui.generated.resources.backup_check_from_other
import app.tandemforactual.ui.generated.resources.backup_check_holds
import app.tandemforactual.ui.generated.resources.backup_check_holds_from
import app.tandemforactual.ui.generated.resources.backup_check_holds_made
import app.tandemforactual.ui.generated.resources.backup_check_holds_made_from
import app.tandemforactual.ui.generated.resources.backup_check_nothing

/**
 * A backup of the open budget: Actual's database with the Tandem extras inside, encrypted with [passphrase] when one
 * is set.
 */
internal suspend fun buildBackup(
    session: TandemMobileSession,
    state: AppState,
    today: String,
    passphrase: String?,
): MadeBackup {
    val source = PlanningBackupSource(state.selectedBudgetId, state.selectedBudget, today)
    val inputs = state.planningInputsByBudget[source.budgetId]?.toJson()
    val records = session.planning.backupRecords(source.budgetId)
    val extras = if (records == null && inputs == null) null else planningBackupJson(records.orEmpty(), source, inputs)
    val built =
        session.apiClient.budgetBackup(
            source.budgetId,
            state.encryptedPassword.takeIf { it.isNotBlank() },
            source.budgetName,
            extras,
            passphrase,
            photos = session.planning.backupPhotos(source.budgetId, records.orEmpty()),
        )
    return MadeBackup(built.bytes, built.photosLeftOut, session.unsentChangeCount(source.budgetId))
}

/** The Tandem extras a backup holds that this version of Tandem can restore. */
internal val OpenedBackup.Contents.extras: List<Triple<String, String, kotlinx.serialization.json.JsonObject>>
    get() = planningRecords.orEmpty().filter { (_, type, _) -> PlanningStore.isBackedUp(type) }

/** What an opened backup holds, when it was made and from which budget, in one sentence. */
internal fun describeBackup(
    backup: OpenedBackup.Contents,
    selectedBudgetId: String,
): UiText {
    val parts = backupParts(backup)
    val made = backup.createdOn?.let(::formatLiveDate) ?: backup.exportedAt?.let(::platformFormatDateAtEpochMilliseconds)
    val from = backupSource(backup, selectedBudgetId)
    return when {
        made != null && from != null -> uiText(Res.string.backup_check_holds_made_from, parts, made, from)
        made != null -> uiText(Res.string.backup_check_holds_made, parts, made)
        from != null -> uiText(Res.string.backup_check_holds_from, parts, from)
        else -> uiText(Res.string.backup_check_holds, parts)
    }
}

private fun backupParts(backup: OpenedBackup.Contents): UiText {
    val extras =
        backup.extras.size
            .takeIf { it > 0 }
            ?.let { pluralUiText(Res.plurals.backup_check_extras, it, formatInteger(it)) }
    return when {
        backup.hasDatabase && extras != null -> uiText(Res.string.backup_check_budget_and, extras)
        backup.hasDatabase -> uiText(Res.string.backup_check_budget)
        extras != null -> extras
        else -> uiText(Res.string.backup_check_nothing)
    }
}

private fun backupSource(
    backup: OpenedBackup.Contents,
    selectedBudgetId: String,
): UiText? =
    backup.budgetId
        ?.takeIf { it != selectedBudgetId }
        ?.let {
            backup.budgetName?.let { name -> uiText(Res.string.backup_check_from_named, name) }
                ?: uiText(Res.string.backup_check_from_other)
        }
