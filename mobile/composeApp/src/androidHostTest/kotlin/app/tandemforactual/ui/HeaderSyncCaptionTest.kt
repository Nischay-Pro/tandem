package app.tandemforactual.ui

import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.MainCloudStatus
import app.tandemforactual.ui.core.state.headerSyncCaption
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_sync_needs_review
import app.tandemforactual.ui.generated.resources.activity_sync_waiting
import app.tandemforactual.ui.generated.resources.bank_synced_at
import app.tandemforactual.ui.generated.resources.budget_waiting_to_sync
import app.tandemforactual.ui.generated.resources.sync_caption_failed
import app.tandemforactual.ui.generated.resources.sync_caption_just_now
import app.tandemforactual.ui.generated.resources.sync_caption_minutes_ago
import app.tandemforactual.ui.generated.resources.sync_caption_waiting_changes
import app.tandemforactual.ui.generated.resources.sync_saved_on_this_device
import app.tandemforactual.ui.generated.resources.sync_syncing
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HeaderSyncCaptionTest {
    private val now = 10_000_000L

    private fun caption(
        status: MainCloudStatus = MainCloudStatus.SYNCED,
        writes: List<String> = emptyList(),
        last: Long? = now,
    ) = headerSyncCaption(status, writes, last, now) { _, _ -> "today at 9:41" }

    @Test
    fun explainsSyncStateInPlainWords() {
        assertEquals(uiText(Res.string.sync_caption_just_now), caption(last = now - 30_000))
        assertEquals(pluralUiText(Res.plurals.sync_caption_minutes_ago, 5, 5), caption(last = now - 5 * 60_000))
        assertEquals(uiText(Res.string.bank_synced_at, "today at 9:41"), caption(last = now - 2 * 3_600_000))
        assertEquals(uiText(Res.string.sync_syncing), caption(MainCloudStatus.SYNCING))
        assertEquals(uiText(Res.string.sync_caption_failed), caption(MainCloudStatus.ERROR))
        assertEquals(uiText(Res.string.sync_saved_on_this_device), caption(MainCloudStatus.OFF))
        assertNull(caption(last = null))
    }

    @Test
    fun countsChangesThatAreWaitingOrNeedReview() {
        assertEquals(pluralUiText(Res.plurals.activity_sync_waiting, 1, 1), caption(writes = listOf("queued", "committed")))
        assertEquals(pluralUiText(Res.plurals.activity_sync_waiting, 2, 2), caption(MainCloudStatus.OFF, listOf("queued", "sending")))
        assertEquals(
            pluralUiText(Res.plurals.activity_sync_needs_review, 1, 1),
            caption(MainCloudStatus.ERROR, listOf("conflict", "queued")),
        )
        assertEquals(pluralUiText(Res.plurals.activity_sync_needs_review, 2, 2), caption(writes = listOf("uncertain", "rejected")))
        assertEquals(
            pluralUiText(Res.plurals.sync_caption_waiting_changes, 2, 2),
            caption(MainCloudStatus.WAITING, listOf("queued", "sending")),
        )
        assertEquals(pluralUiText(Res.plurals.sync_caption_waiting_changes, 1, 1), caption(MainCloudStatus.WAITING, listOf("queued")))
        assertEquals(uiText(Res.string.budget_waiting_to_sync), caption(MainCloudStatus.WAITING))
    }
}
