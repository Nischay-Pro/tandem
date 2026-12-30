package app.tandemforactual.ui.feature.rules

import app.tandemforactual.data.store.PayeeDuplicateGroup
import app.tandemforactual.ui.core.DELETE_ACTION
import app.tandemforactual.ui.core.MERGE_ACTION
import app.tandemforactual.ui.core.RENAME_ACTION
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.BudgetEdits
import app.tandemforactual.ui.core.session.budget.manageBudgetPayee
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.rules_cleanup_stopped
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** One change a duplicate group makes: a payee merged into the one kept, or the kept payee given the tidy name. */
internal sealed interface PayeeCleanupStep {
    data class Merge(
        val payeeId: String,
        val intoId: String,
    ) : PayeeCleanupStep

    data class Rename(
        val payeeId: String,
        val name: String,
    ) : PayeeCleanupStep

    data class Delete(
        val payeeId: String,
    ) : PayeeCleanupStep
}

/** Every other member merged into the kept payee, then the kept payee renamed when its name isn't the suggested one. */
internal fun payeeCleanupSteps(group: PayeeDuplicateGroup): List<PayeeCleanupStep> {
    val keep = group.members.first { it.id == group.keepId }
    val merges = group.members.filter { it.id != keep.id }.map { PayeeCleanupStep.Merge(it.id, keep.id) }
    return merges + listOfNotNull(PayeeCleanupStep.Rename(keep.id, group.name).takeIf { keep.name != group.name })
}

/** Identifies a group by its members, so a group marked as not duplicates stays hidden until its members change. */
internal fun payeeGroupKey(group: PayeeDuplicateGroup): String =
    group.members
        .map { it.id }
        .sorted()
        .joinToString(",")

internal fun decodePayeeGroupKeys(stored: String?): Set<String> = stored?.split("\n")?.filter { it.isNotBlank() }?.toSet() ?: emptySet()

internal fun encodePayeeGroupKeys(keys: Set<String>): String = keys.sorted().joinToString("\n")

internal fun notDuplicatesKey(budgetId: String): String = "internal:payee-not-duplicates:$budgetId"

internal fun mergePayeeGroups(
    groups: List<PayeeDuplicateGroup>,
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
) = runPayeeCleanupSteps(groups.flatMap(::payeeCleanupSteps), state, mobileSession, scope)

internal fun runPayeeCleanupSteps(
    steps: List<PayeeCleanupStep>,
    state: AppState,
    mobileSession: TandemMobileSession,
    scope: CoroutineScope,
) {
    val budgetId = state.selectedBudgetId
    val password = state.encryptedPassword.takeIf { it.isNotBlank() }
    val edits = mobileSession.budgetEdits
    var done = 0
    val stopped = { pluralUiText(Res.plurals.rules_cleanup_stopped, steps.size, formatInteger(done), formatInteger(steps.size)) }
    scope.launch {
        mobileSession.finishing(budgetId, notice = stopped) { budget ->
            for (step in steps) {
                if (!edits.apply(step, budget, password)) break
                done++
            }
            done == steps.size
        }
    }
}

private suspend fun BudgetEdits.apply(
    step: PayeeCleanupStep,
    budgetId: String,
    password: String?,
): Boolean =
    when (step) {
        is PayeeCleanupStep.Merge -> manageBudgetPayee(budgetId, step.payeeId, MERGE_ACTION, null, step.intoId, password)
        is PayeeCleanupStep.Rename -> manageBudgetPayee(budgetId, step.payeeId, RENAME_ACTION, step.name, null, password)
        is PayeeCleanupStep.Delete -> manageBudgetPayee(budgetId, step.payeeId, DELETE_ACTION, null, null, password)
    }
