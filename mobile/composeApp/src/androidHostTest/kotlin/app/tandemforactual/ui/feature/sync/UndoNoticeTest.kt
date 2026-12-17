package app.tandemforactual.ui.feature.sync

import app.tandemforactual.data.actual.UndoResult
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.sync_history_undo_done
import app.tandemforactual.ui.generated.resources.sync_history_undo_failed
import app.tandemforactual.ui.generated.resources.sync_history_undo_gone
import app.tandemforactual.ui.generated.resources.sync_history_undo_nothing
import app.tandemforactual.ui.generated.resources.sync_history_undo_partial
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
        assertEquals(uiText(Res.string.sync_history_undo_done) to InlineMessageKind.SUCCESS, undoNotice(UndoResult(2, 0, 1), null))
    }
}
