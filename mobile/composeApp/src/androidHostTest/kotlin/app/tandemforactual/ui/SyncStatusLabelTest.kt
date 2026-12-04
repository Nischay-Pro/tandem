package app.tandemforactual.ui

import app.tandemforactual.ui.core.state.writeStatusLabel
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_waiting_to_sync
import app.tandemforactual.ui.generated.resources.sync_mutation_summary_change
import app.tandemforactual.ui.generated.resources.sync_needs_review
import app.tandemforactual.ui.generated.resources.sync_rejected_title
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_sending
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_unknown
import app.tandemforactual.ui.generated.resources.sync_write_discarded
import app.tandemforactual.ui.generated.resources.sync_write_saved
import kotlin.test.assertEquals
import org.junit.Test

class SyncStatusLabelTest {
    @Test
    fun editStatesUseTheSameNamesAcrossTheSyncCenterAndReviewScreens() {
        assertEquals(Res.string.sync_needs_review, writeStatusLabel("conflict"))
        assertEquals(Res.string.sync_uncertain_heading_unknown, writeStatusLabel("uncertain"))
        assertEquals(Res.string.sync_rejected_title, writeStatusLabel("rejected"))
        assertEquals(Res.string.budget_waiting_to_sync, writeStatusLabel("queued"))
        assertEquals(Res.string.sync_uncertain_heading_sending, writeStatusLabel("sending"))
        assertEquals(Res.string.sync_write_saved, writeStatusLabel("committed"))
        assertEquals(Res.string.sync_write_discarded, writeStatusLabel("discarded"))
        assertEquals(Res.string.sync_mutation_summary_change, writeStatusLabel("other"))
    }
}
