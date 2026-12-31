package app.tandemforactual.ui.feature.sync

import app.tandemforactual.data.actual.UndoResult
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_history_undo_done
import app.tandemforactual.ui.generated.resources.sync_history_undo_failed
import app.tandemforactual.ui.generated.resources.sync_history_undo_gone
import app.tandemforactual.ui.generated.resources.sync_history_undo_kept
import app.tandemforactual.ui.generated.resources.sync_history_undo_kept_deleted
import app.tandemforactual.ui.generated.resources.sync_history_undo_nothing
import app.tandemforactual.ui.generated.resources.sync_history_undo_partial
import app.tandemforactual.ui.generated.resources.sync_history_undo_unknown
import app.tandemforactual.ui.generated.resources.sync_history_undo_unknown_none
import kotlin.test.Test
import kotlin.test.assertEquals

class UndoNoticeTest {
    @Test
    fun everyUndoSaysHowItWent() {
        val server = "Actual refused the change".asUiText()

        assertEquals(uiText(Res.string.sync_history_undo_failed) to InlineMessageKind.ERROR, undoNotice(null, null))
        assertEquals(server to InlineMessageKind.ERROR, undoNotice(null, server))
        assertEquals(uiText(Res.string.sync_history_undo_gone) to InlineMessageKind.WARNING, undoNotice(UndoResult(0, 0, 1), null))
        assertEquals(uiText(Res.string.sync_history_undo_nothing) to InlineMessageKind.WARNING, undoNotice(UndoResult(0, 2), null))
        assertEquals(uiText(Res.string.sync_history_undo_partial) to InlineMessageKind.SUCCESS, undoNotice(UndoResult(1, 1), null))
        val some = uiText(Res.string.sync_history_undo_unknown) to InlineMessageKind.WARNING
        val all = uiText(Res.string.sync_history_undo_unknown_none) to InlineMessageKind.WARNING
        assertEquals(some, undoNotice(UndoResult(1, 0, 0, 1), null))
        assertEquals(all, undoNotice(UndoResult(0, 0, 0, 2), null))
        assertEquals(uiText(Res.string.sync_history_undo_done) to InlineMessageKind.SUCCESS, undoNotice(UndoResult(2, 0, 1), null))
        val kept = uiText(Res.string.sync_history_undo_kept) to InlineMessageKind.WARNING
        assertEquals(kept, undoNotice(UndoResult(0, 0, kept = 1), null))
        assertEquals(kept, undoNotice(UndoResult(2, 0, unknown = 1, kept = 1), null))
        val gone = uiText(Res.string.sync_history_undo_kept_deleted) to InlineMessageKind.WARNING
        assertEquals(gone, undoNotice(UndoResult(0, 0, kept = 2, gone = 2), null))
        assertEquals(kept, undoNotice(UndoResult(0, 0, kept = 2, gone = 1), null))
    }
}
