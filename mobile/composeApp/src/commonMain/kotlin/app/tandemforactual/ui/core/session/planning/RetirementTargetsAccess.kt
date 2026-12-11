package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.planning.RetirementTargets
import app.tandemforactual.data.planning.retirementTargets
import app.tandemforactual.data.planning.saveRetirementTargets
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** The budget's savings rate target, salary and milestone choice; the defaults when its planning store isn't open. */
internal fun PlanningController.retirementTargets(budgetId: String): Flow<RetirementTargets> =
    planningStore(budgetId)?.retirementTargets() ?: flowOf(RetirementTargets())

/** Saves the targets, or says why not when the budget is read-only. */
internal suspend fun PlanningController.saveRetirementTargets(
    budgetId: String,
    targets: RetirementTargets,
): Boolean = writableStore(budgetId)?.saveRetirementTargets(targets) != null
