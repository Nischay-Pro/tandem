package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BudgetChangeHistory
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.actual.CrdtValue
import app.tandemforactual.data.actual.FieldChange
import app.tandemforactual.data.actual.RowChange
import app.tandemforactual.data.actual.UndoResult
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.transactions.revertDeleteSets
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_undo_change_failed
import app.tandemforactual.ui.generated.resources.sync_history_undo_done
import app.tandemforactual.ui.generated.resources.sync_history_undo_nothing
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking

class RevertDeleteSetsTest {
    private fun delete(row: String) = RowChange("transactions", row, listOf(FieldChange("tombstone", null, CrdtValue.Number(1.0), "t")))

    private fun edit(row: String) = RowChange("transactions", row, listOf(FieldChange("notes", null, CrdtValue.Text("x"), "t")))

    private fun set(
        id: String,
        vararg rows: RowChange,
    ) = ChangeSet(id, 1L, "node", rows.toList())

    @Test
    fun aSentDeleteIsUndoneBySettingsThatDeletedIt() =
        runBlocking {
            val history = BudgetChangeHistory("node", listOf(set("a", delete("t1")), set("b", edit("t1")), set("c", delete("t2"))))
            val undone = mutableListOf<String>()
            val outcome =
                revertDeleteSets(history, setOf("t1")) {
                    undone += it
                    UndoResult(1, 0)
                }
            assertEquals(listOf("a"), undone)
            assertEquals(uiText(Res.string.sync_history_undo_done) to InlineMessageKind.SUCCESS, outcome)
        }

    @Test
    fun anUndoThatChangesNothingIsSaidSo() =
        runBlocking {
            val history = BudgetChangeHistory("node", listOf(set("a", delete("t1"))))
            assertEquals(
                uiText(Res.string.sync_history_undo_nothing) to InlineMessageKind.WARNING,
                revertDeleteSets(history, setOf("t1")) { UndoResult(0, 1) },
            )
        }

    @Test
    fun anUnreadableHistoryNoDeleteOrAFailedUndoIsAFailure() =
        runBlocking {
            val failed = uiText(Res.string.session_undo_change_failed) to InlineMessageKind.ERROR
            assertEquals(failed, revertDeleteSets(null, setOf("t1")) { UndoResult(1, 0) })
            assertEquals(
                failed,
                revertDeleteSets(BudgetChangeHistory("node", listOf(set("a", edit("t1")))), setOf("t1")) { UndoResult(1, 0) },
            )
            assertEquals(failed, revertDeleteSets(BudgetChangeHistory("node", listOf(set("a", delete("t1")))), setOf("t1")) { null })
        }

    @Test
    fun aSetThatAlsoChangedSomethingElseStaysAsItWasAndTheOtherSideOfATransferComesBack() =
        runBlocking {
            val undone = mutableListOf<String>()
            val record: suspend (String) -> UndoResult? = {
                undone += it
                UndoResult(1, 0)
            }
            val mixed = BudgetChangeHistory("node", listOf(set("mixed", delete("t1"), edit("t9"))))
            val failed = uiText(Res.string.session_undo_change_failed) to InlineMessageKind.ERROR
            assertEquals(failed, revertDeleteSets(mixed, setOf("t1"), record))
            val withOtherRow = BudgetChangeHistory("node", listOf(set("other", delete("t1"), RowChange("payees", "p", emptyList()))))
            assertEquals(failed, revertDeleteSets(withOtherRow, setOf("t1"), record))
            assertEquals(emptyList(), undone)

            val transfer = BudgetChangeHistory("node", listOf(set("pair", delete("t1"), delete("t1-other"))))
            assertEquals(
                uiText(Res.string.sync_history_undo_done) to InlineMessageKind.SUCCESS,
                revertDeleteSets(transfer, setOf("t1"), record),
            )
            assertEquals(listOf("pair"), undone)
        }
}
