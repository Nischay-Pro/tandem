package app.tandemforactual.api.client

import app.tandemforactual.data.actual.ActualChangeHistory
import app.tandemforactual.data.actual.ActualDataHealth
import app.tandemforactual.data.actual.ActualEditException
import app.tandemforactual.data.actual.ActualRuleDiagnostics
import app.tandemforactual.data.actual.ActualSignCheck
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.actual.GoalTemplateEngine
import app.tandemforactual.data.actual.HealthIssue
import app.tandemforactual.data.actual.OwnEdit
import app.tandemforactual.data.actual.RuleFinding
import app.tandemforactual.data.actual.SignCheckFinding
import app.tandemforactual.data.actual.UndoResult
import app.tandemforactual.data.actual.ownOperationIds
import app.tandemforactual.data.store.requireWritable

suspend fun ActualDirectBudget.signCheck(
    accountId: String,
    isCard: Boolean,
    today: String,
): SignCheckFinding? = locked { ActualSignCheck(writer) { today }.check(accountId, isCard) }

suspend fun ActualDirectBudget.signChecks(
    accounts: Map<String, Boolean>,
    today: String,
): List<SignCheckFinding> = locked { ActualSignCheck(writer) { today }.checkAll(accounts) }

suspend fun ActualDirectBudget.dismissSignCheck(
    accountId: String,
    through: String,
    today: String,
) = locked { ActualSignCheck(writer) { today }.dismiss(accountId, through) }

suspend fun ActualDirectBudget.fileImportFlip(
    accountId: String,
    fileType: String,
    today: String,
): Boolean = locked { ActualSignCheck(writer) { today }.fileFlip(accountId, fileType) }

/** Runs [block] on the budget's goal templates with the rules of the release its edits follow. */
suspend fun <T> ActualDirectBudget.goalTemplates(
    today: String,
    waitingNotes: Map<String, String> = emptyMap(),
    block: (GoalTemplateEngine) -> T,
): T {
    server.readRelease()
    return locked { block(GoalTemplateEngine(db, today, releaseForEdits, waitingNotes)) }
}

suspend fun ActualDirectBudget.dataHealth(today: String): List<HealthIssue> {
    syncWhenPossible()
    return locked { ActualDataHealth(db).check(today) }
}

suspend fun ActualDirectBudget.ruleDiagnostics(): List<RuleFinding> = locked { ActualRuleDiagnostics(db).check() }

suspend fun ActualDirectBudget.changeHistory(limit: Int): List<ChangeSet> {
    syncWhenPossible()
    return deviceChangeHistory(limit)
}

/** The edits this device already holds, without asking Actual. */
suspend fun ActualDirectBudget.deviceChangeHistory(limit: Int): List<ChangeSet> = locked { ActualChangeHistory(writer).recent(limit) }

/**
 * Reverts one edit from the change history against freshly synced state, then uploads the reversal. The budget is held
 * only while reverting, so other saves don't wait for the server.
 */
suspend fun ActualDirectBudget.undoChange(
    id: String,
    waiting: suspend () -> Set<String>?,
    own: suspend (List<String>) -> List<OwnEdit>,
): UndoResult {
    writeLock.requireWritable(groupId)
    synchronize()
    return locked {
        writeLock.requireWritable(groupId)
        val history = ActualChangeHistory(writer)
        val set =
            history.recent(UNDO_SEARCH_LIMIT).firstOrNull { it.id == id }
                ?: throw ActualEditException("This change is too old to undo", "change_not_found")
        history.undo(set, own(set.ownOperationIds(db)), waiting())
    }.also { syncWhenPossible() }
}

private const val UNDO_SEARCH_LIMIT = 200
