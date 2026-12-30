package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BudgetChangeHistory
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.actual.CrdtValue
import app.tandemforactual.data.actual.FieldChange
import app.tandemforactual.data.actual.RowChange
import app.tandemforactual.data.actual.UndoResult
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.transactions.messageToShow
import app.tandemforactual.ui.core.session.transactions.revertDeleteSets
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_undo_change_failed
import app.tandemforactual.ui.generated.resources.session_undo_open_history
import app.tandemforactual.ui.generated.resources.session_undo_partial
import app.tandemforactual.ui.generated.resources.session_undo_partial_history
import app.tandemforactual.ui.generated.resources.sync_history_undo_done
import app.tandemforactual.ui.generated.resources.sync_history_undo_kept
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

    private fun outcome(
        history: BudgetChangeHistory?,
        vararg ids: String,
        undo: suspend (String) -> UndoResult?,
    ) = runBlocking { revertDeleteSets(history, ids.toSet(), undo) }

    private val failed = uiText(Res.string.session_undo_change_failed) to InlineMessageKind.ERROR

    @Test
    fun aSentDeleteIsUndoneBySettingsThatDeletedIt() {
        val history = BudgetChangeHistory("node", listOf(set("a", delete("t1")), set("b", edit("t1")), set("c", delete("t2"))))
        val undone = mutableListOf<String>()
        val result =
            outcome(history, "t1") {
                undone += it
                UndoResult(1, 0)
            }
        assertEquals(listOf("a"), undone)
        assertEquals(uiText(Res.string.sync_history_undo_done) to InlineMessageKind.SUCCESS, result.message)
        assertEquals(emptySet(), result.unresolved)
    }

    @Test
    fun anUndoThatChangesNothingIsSaidSo() {
        val history = BudgetChangeHistory("node", listOf(set("a", delete("t1"))))
        assertEquals(
            uiText(Res.string.sync_history_undo_nothing) to InlineMessageKind.WARNING,
            outcome(history, "t1") { UndoResult(0, 1) }.message,
        )
    }

    @Test
    fun anEntryKeptDeletedIsSaidSo() {
        val history = BudgetChangeHistory("node", listOf(set("a", delete("t1"))))
        assertEquals(
            uiText(Res.string.sync_history_undo_kept) to InlineMessageKind.WARNING,
            outcome(history, "t1") { UndoResult(0, 0, kept = 1) }.message,
        )
    }

    @Test
    fun anUnreadableHistoryOrNoDeleteIsAFailureThatCanBeTriedAgain() {
        listOf(null, BudgetChangeHistory("node", listOf(set("a", edit("t1"))))).forEach { history ->
            val result = outcome(history, "t1") { UndoResult(1, 0) }
            assertEquals(failed, result.message)
            assertEquals(setOf("t1"), result.unresolved)
        }
    }

    @Test
    fun aFailedUndoAddsNoSecondNoticeAndKeepsItsIds() {
        val result = outcome(BudgetChangeHistory("node", listOf(set("a", delete("t1")))), "t1") { null }
        assertEquals(null, result.message)
        assertEquals(setOf("t1"), result.unresolved)
    }

    @Test
    fun aPartialUndoKeepsOnlyTheIdsThatFailed() {
        val history = BudgetChangeHistory("node", listOf(set("a", delete("t1")), set("b", delete("t2")), set("c", delete("t3"))))
        val result = outcome(history, "t1", "t2", "t3") { if (it == "b") null else UndoResult(1, 0) }
        assertEquals(uiText(Res.string.session_undo_partial, 2, 3) to InlineMessageKind.WARNING, result.message)
        assertEquals(setOf("t2"), result.unresolved)
    }

    @Test
    fun deletingOneSplitPartAlsoUpdatingItsParentIsUndone() {
        val parent =
            RowChange(
                "transactions",
                "parent",
                listOf(FieldChange("error", null, CrdtValue.Text("e"), "t"), FieldChange("isParent", null, CrdtValue.Number(0.0), "t")),
            )
        val undone = mutableListOf<String>()
        val result =
            outcome(BudgetChangeHistory("node", listOf(set("part", delete("t1"), parent))), "t1") {
                undone += it
                UndoResult(2, 0)
            }
        assertEquals(listOf("part"), undone)
        assertEquals(uiText(Res.string.sync_history_undo_done) to InlineMessageKind.SUCCESS, result.message)
    }

    @Test
    fun aSetThatAlsoChangedSomethingElseStaysAsItWasAndPointsToChangeHistory() {
        val undone = mutableListOf<String>()
        val record: suspend (String) -> UndoResult? = {
            undone += it
            UndoResult(1, 0)
        }
        val open = uiText(Res.string.session_undo_open_history) to InlineMessageKind.WARNING
        val mixed = BudgetChangeHistory("node", listOf(set("mixed", delete("t1"), edit("t9"))))
        assertEquals(open, outcome(mixed, "t1", undo = record).message)
        val withOtherRow = BudgetChangeHistory("node", listOf(set("other", delete("t1"), RowChange("payees", "p", emptyList()))))
        val result = outcome(withOtherRow, "t1", undo = record)
        assertEquals(open, result.message)
        assertEquals(emptySet(), result.unresolved)
        assertEquals(emptyList(), undone)

        val transfer = BudgetChangeHistory("node", listOf(set("pair", delete("t1"), delete("t1-other"))))
        assertEquals(uiText(Res.string.sync_history_undo_done) to InlineMessageKind.SUCCESS, outcome(transfer, "t1", undo = record).message)
        assertEquals(listOf("pair"), undone)
    }

    @Test
    fun aDeleteLeftInASharedSetIsNotReportedAsUndone() {
        val history = BudgetChangeHistory("node", listOf(set("a", delete("t1")), set("shared", delete("t2"), edit("t9"))))
        val result = outcome(history, "t1", "t2") { UndoResult(1, 0) }
        assertEquals(uiText(Res.string.session_undo_open_history) to InlineMessageKind.WARNING, result.message)
        assertEquals(emptySet(), result.unresolved)
    }

    @Test
    fun sharedDeletesAreSaidToBeInChangeHistoryWhenACleanSetFailsToo() {
        val shared = set("shared", delete("t2"), edit("t9"))
        val history = BudgetChangeHistory("node", listOf(set("a", delete("t1")), set("b", delete("t3")), shared))
        val partial = outcome(history, "t1", "t2", "t3") { if (it == "b") null else UndoResult(1, 0) }
        assertEquals(uiText(Res.string.session_undo_partial_history, 1, 2) to InlineMessageKind.WARNING, partial.message)
        assertEquals(setOf("t3"), partial.unresolved)

        val none = outcome(BudgetChangeHistory("node", listOf(set("b", delete("t3")), shared)), "t2", "t3") { null }
        assertEquals(uiText(Res.string.session_undo_open_history) to InlineMessageKind.WARNING, none.message)
        assertEquals(setOf("t3"), none.unresolved)
    }

    @Test
    fun aFailedUndoThatShowedNothingGetsTheFailureMessage() {
        val result = outcome(BudgetChangeHistory("node", listOf(set("a", delete("t1")))), "t1") { null }
        assertEquals(null, result.message)
        assertEquals(failed, result.messageToShow(ownNoticeShown = false))
        assertEquals(null, result.messageToShow(ownNoticeShown = true))
    }
}
