package app.tandemforactual.ui.core.session

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.data.store.ReadOnlyNoticeCounts
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.data.store.clearReadOnlyNotices
import app.tandemforactual.data.store.heldWriteCount
import app.tandemforactual.data.store.isLocked
import app.tandemforactual.data.store.readOnlyNoticeAfterSync
import app.tandemforactual.data.store.recordReadOnlyRefusal
import app.tandemforactual.ui.core.automation.automationViaShortcuts
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.load
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.read_only_alert_held
import app.tandemforactual.ui.generated.resources.read_only_alert_open
import app.tandemforactual.ui.generated.resources.read_only_alert_refused
import app.tandemforactual.ui.generated.resources.read_only_alert_title
import app.tandemforactual.ui.generated.resources.read_only_change_not_saved
import app.tandemforactual.ui.generated.resources.read_only_confirm_automation_apps
import app.tandemforactual.ui.generated.resources.read_only_confirm_automations
import app.tandemforactual.ui.generated.resources.read_only_confirm_background
import app.tandemforactual.ui.generated.resources.read_only_confirm_bank_history
import app.tandemforactual.ui.generated.resources.read_only_confirm_pending
import app.tandemforactual.ui.generated.resources.read_only_confirm_schedules
import app.tandemforactual.ui.generated.resources.read_only_turn_off
import app.tandemforactual.ui.generated.resources.session_read_only_actual
import app.tandemforactual.ui.generated.resources.session_read_only_other_server
import app.tandemforactual.ui.generated.resources.session_read_only_sample
import org.jetbrains.compose.resources.getString

/** Why a change wasn't saved, for each kind of read-only. */
internal fun readOnlyRefusalText(reason: ReadOnlyReason): UiText =
    when (reason) {
        ReadOnlyReason.SAMPLE_BUDGET -> uiText(Res.string.session_read_only_sample)
        ReadOnlyReason.ACTUAL_UNSUPPORTED -> uiText(Res.string.session_read_only_actual)
        ReadOnlyReason.LOCKED -> uiText(Res.string.read_only_change_not_saved)
        ReadOnlyReason.OTHER_SERVER -> uiText(Res.string.session_read_only_other_server)
    }

/** The notice for a refused change; only "Lock editing" can be turned off, so only it offers the setting. */
internal fun readOnlyNotice(
    id: Long,
    reason: ReadOnlyReason,
): UndoNotice {
    val canTurnOff = reason == ReadOnlyReason.LOCKED
    return UndoNotice(
        id = id,
        message = readOnlyRefusalText(reason),
        budgetId = "",
        transactionIds = emptySet(),
        kind = InlineMessageKind.WARNING,
        openRoute = AppRoute.SECURITY_PRIVACY.takeIf { canTurnOff },
        actionLabel = uiText(Res.string.read_only_turn_off).takeIf { canTurnOff },
    )
}

/** A read-only notification's title and text. */
data class ReadOnlyAlert(
    val title: String,
    val message: String,
)

/**
 * The one notification that says what read-only held back outside the app: changes automations, the watch or a
 * notification action tried, and changes a background sync left waiting. It is updated in place, never stacked.
 */
object ReadOnlyAlerts {
    /** After a background sync: what to post while read-only, or null when it's off or nothing changed since last time. */
    suspend fun afterSync(
        database: TandemDatabase,
        repository: LocalBudgetRepository,
        budgetId: String,
    ): ReadOnlyAlert? {
        val store = AppPreferencesStore(database)
        if (!PreferenceWriteLock(database).isLocked()) {
            store.clearReadOnlyNotices()
            return null
        }
        return store.readOnlyNoticeAfterSync(repository.heldWriteCount(budgetId))?.let { text(it) }
    }

    /** After a change from outside the app was refused: what the notification should now say. */
    suspend fun refused(database: TandemDatabase): ReadOnlyAlert = text(AppPreferencesStore(database).recordReadOnlyRefusal())

    internal suspend fun text(counts: ReadOnlyNoticeCounts): ReadOnlyAlert =
        ReadOnlyAlert(
            getString(Res.string.read_only_alert_title),
            readOnlyAlertMessage(counts)
                .map {
                    it.load(maskNames = false)
                }.joinToString(" "),
        )
}

internal fun readOnlyAlertMessage(counts: ReadOnlyNoticeCounts): List<UiText> =
    listOfNotNull(
        counts.refused.takeIf { it > 0 }?.let { pluralUiText(Res.plurals.read_only_alert_refused, it, it) },
        counts.held.takeIf { it > 0 }?.let { pluralUiText(Res.plurals.read_only_alert_held, it, it) },
        uiText(Res.string.read_only_alert_open),
    )

/** What turning read-only on will hold back, for the confirmation; the bank line only when the budget has linked banks. */
internal fun readOnlyConfirmationLines(
    pendingWrites: Int,
    hasBankLinks: Boolean,
    viaShortcuts: Boolean = automationViaShortcuts,
): List<UiText> =
    listOfNotNull(
        pendingWrites.takeIf { it > 0 }?.let { pluralUiText(Res.plurals.read_only_confirm_pending, it, it) },
        uiText(Res.string.read_only_confirm_schedules),
        uiText(Res.string.read_only_confirm_background),
        uiText(if (viaShortcuts) Res.string.read_only_confirm_automations else Res.string.read_only_confirm_automation_apps),
        uiText(Res.string.read_only_confirm_bank_history).takeIf { hasBankLinks },
    )
