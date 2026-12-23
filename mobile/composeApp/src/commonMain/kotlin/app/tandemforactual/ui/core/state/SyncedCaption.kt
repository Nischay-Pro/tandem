package app.tandemforactual.ui.core.state

import app.tandemforactual.ui.core.MILLIS_PER_HOUR
import app.tandemforactual.ui.core.MILLIS_PER_MINUTE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bank_synced_at
import app.tandemforactual.ui.generated.resources.sync_caption_just_now
import app.tandemforactual.ui.generated.resources.sync_caption_minutes_ago

/** "Synced just now", "Synced 5 min ago", or "Synced" and the day once it's over an hour ago. */
internal fun syncedCaption(
    lastSyncedAtEpochMs: Long,
    nowEpochMs: Long,
    formatMoment: (Long, Long) -> String,
): UiText {
    val passed = nowEpochMs - lastSyncedAtEpochMs
    return when {
        passed < MILLIS_PER_MINUTE -> uiText(Res.string.sync_caption_just_now)
        passed < MILLIS_PER_HOUR -> minutesAgoCaption((passed / MILLIS_PER_MINUTE).toInt())
        else -> uiText(Res.string.bank_synced_at, formatMoment(lastSyncedAtEpochMs, nowEpochMs))
    }
}

internal fun minutesAgoCaption(minutes: Int): UiText = pluralUiText(Res.plurals.sync_caption_minutes_ago, minutes, minutes)
