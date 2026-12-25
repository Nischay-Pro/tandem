@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.showsBudget
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.readSaved

private fun planningEditorsForm(screen: String) = "planning-editors-$screen"

private fun SavingsGoal.encode(): List<Any?> = listOf(id, name, targetMinor, currency, targetDate, categoryId, accountId, shared)

private fun decodeGoal(saved: Any?): SavingsGoal? =
    readSaved(saved) {
        SavingsGoal(string(), string(), long(), string(), nullableString(), nullableString(), nullableString(), bool())
    }

private fun decodeAccount(saved: Any?): LiveAccountSummary? =
    readSaved(saved) {
        val id = string()
        val name = string()
        val kindName = string()
        val kind = AccountKind.entries.firstOrNull { it.name == kindName }
        val offBudget = bool()
        kind?.let { LiveAccountSummary(id, name, null, it, offBudget) }
    }

/** The open goal or debt sheet as plain values, or null when none is open. */
internal fun PlanningEditors.snapshot(): List<Any?>? {
    val account = debtAccount
    if (!goalVisible && account == null) return null
    return listOf(goalVisible, goal?.encode(), account?.let { listOf(it.id, it.name, it.kind.name, it.offBudget) }, count, changedElsewhere)
}

/** Opens what [saved] held, unless it isn't what [snapshot] makes. */
internal fun PlanningEditors.restore(saved: List<Any?>) {
    val read =
        readSaved(saved) {
            val visible = bool()
            val goalValues = nullableAny()
            val accountValues = nullableAny()
            val openCount = int()
            val changed = bool()
            val restoredGoal = goalValues?.let(::decodeGoal)
            val restoredAccount = accountValues?.let(::decodeAccount)
            val sound = (goalValues == null || restoredGoal != null) && (accountValues == null || restoredAccount != null)
            if (sound) listOf(visible, restoredGoal, restoredAccount, openCount, changed) else null
        }
    read?.let { (visible, restoredGoal, restoredAccount, openCount, changed) ->
        goal = restoredGoal as SavingsGoal?
        goalVisible = visible as Boolean
        debtAccount = restoredAccount as LiveAccountSummary?
        count = openCount as Int
        changedElsewhere = changed as Boolean
        restoredUnchecked = true
    }
}

/** Keeps the open sheet for the system to restore after the process ends, and drops it once its goal or account is gone. */
@Composable
internal fun PlanningEditorsSnapshotEffect(
    state: AppState,
    mobileSession: TandemMobileSession,
    editors: PlanningEditors,
    screen: String,
) {
    val form = planningEditorsForm(screen)
    val budgetId = state.selectedBudgetId
    val goalId = editors.goal?.id
    val planning = mobileSession.planning
    val goalGone = goalId != null && planning.planningRead && planning.savingsGoals.none { it.id == goalId }
    val accountId = editors.debtAccount?.id
    val accountGone =
        accountId != null && mobileSession.showsBudget(budgetId) && mobileSession.accountRecords.none { it.recordId == accountId }
    val current = editors.goal?.let { open -> planning.savingsGoals.firstOrNull { it.id == open.id } }
    LaunchedEffect(planning.planningRead) {
        if (!planning.planningRead || !editors.restoredUnchecked) return@LaunchedEffect
        editors.restoredUnchecked = false
        if (current != null && current != editors.goal) {
            editors.goal = current
            editors.reopen()
        }
    }
    LaunchedEffect(goalGone, accountGone) {
        if (goalGone) editors.goalVisible = false
        if (accountGone) editors.debtAccount = null
    }
    LaunchedEffect(editors, budgetId) {
        snapshotFlow { editors.snapshot() }.collect { values ->
            if (values == null) {
                state.formSnapshots.drop(form)
            } else {
                state.formSnapshots.put(form, budgetId, values)
            }
        }
    }
    DisposableEffect(editors) { onDispose { state.formSnapshots.drop(form) } }
}

internal fun AppState.takePlanningEditors(screen: String): List<Any?>? = formSnapshots.take(planningEditorsForm(screen), selectedBudgetId)
