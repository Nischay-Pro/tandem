package app.tandemforactual.ui

import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.deviceWriteActionLabel
import app.tandemforactual.ui.core.state.deviceWriteStatusLabel
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_history_added
import app.tandemforactual.ui.generated.resources.sync_history_deleted
import app.tandemforactual.ui.generated.resources.sync_history_edited
import app.tandemforactual.ui.generated.resources.sync_needs_review
import app.tandemforactual.ui.generated.resources.sync_rejected_title
import app.tandemforactual.ui.generated.resources.sync_write_discarded
import app.tandemforactual.ui.generated.resources.sync_write_sending
import app.tandemforactual.ui.generated.resources.sync_write_sent
import app.tandemforactual.ui.generated.resources.sync_write_status_unknown
import app.tandemforactual.ui.generated.resources.sync_write_superseded
import app.tandemforactual.ui.generated.resources.sync_write_undone
import app.tandemforactual.ui.generated.resources.transaction_sync_unconfirmed
import app.tandemforactual.ui.generated.resources.transaction_sync_waiting
import kotlin.test.Test
import kotlin.test.assertEquals

class DeviceWriteHistoryTest {
    @Test
    fun labelsDescribeWhatHappenedToEachChange() {
        assertEquals(uiText(Res.string.sync_history_added, "Market"), deviceWriteActionLabel("CREATE", "Market"))
        assertEquals(uiText(Res.string.sync_history_edited, "Market"), deviceWriteActionLabel("UPDATE", "Market"))
        assertEquals(uiText(Res.string.sync_history_deleted, "Market"), deviceWriteActionLabel("DELETE", "Market"))
        assertEquals(uiText(Res.string.sync_write_sent), deviceWriteStatusLabel("committed", null))
        assertEquals(uiText(Res.string.sync_write_undone), deviceWriteStatusLabel("discarded", "discarded-by-user"))
        assertEquals(uiText(Res.string.sync_write_discarded), deviceWriteStatusLabel("discarded", "remote-deleted"))
        assertEquals(uiText(Res.string.sync_write_superseded), deviceWriteStatusLabel("superseded", null))
        assertEquals(uiText(Res.string.sync_needs_review), deviceWriteStatusLabel("conflict", null))
        assertEquals(uiText(Res.string.transaction_sync_waiting), deviceWriteStatusLabel("queued", null))
        assertEquals(uiText(Res.string.sync_write_sending), deviceWriteStatusLabel("sending", null))
        assertEquals(uiText(Res.string.sync_rejected_title), deviceWriteStatusLabel("rejected", null))
        assertEquals(uiText(Res.string.transaction_sync_unconfirmed), deviceWriteStatusLabel("uncertain", null))
        assertEquals(uiText(Res.string.sync_write_status_unknown), deviceWriteStatusLabel("applying", null))
    }
}
