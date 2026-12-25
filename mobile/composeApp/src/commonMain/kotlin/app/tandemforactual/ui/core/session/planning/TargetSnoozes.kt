package app.tandemforactual.ui.core.session.planning

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.TargetSnooze
import app.tandemforactual.data.planning.deleteTargetSnooze
import app.tandemforactual.data.planning.save
import app.tandemforactual.data.planning.targetSnoozes
import app.tandemforactual.ui.core.format.currentMonthId
import app.tandemforactual.ui.core.format.named
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_target_snoozed_notice
import app.tandemforactual.ui.generated.resources.budget_target_unsnoozed_notice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Snoozes the category's target for [month], with the planning undo notice. */
internal suspend fun TandemMobileSession.snoozeTarget(
    budgetId: String,
    categoryId: String,
    categoryName: String,
    month: String,
): Boolean =
    savePlanningWithUndo(budgetId, uiText(Res.string.budget_target_snoozed_notice, named(categoryName))) {
        planning.snoozeTarget(budgetId, categoryId, month)
    }

/** Lets the category's target count again, with the planning undo notice. */
internal suspend fun TandemMobileSession.unsnoozeTarget(
    budgetId: String,
    categoryId: String,
    categoryName: String,
): Boolean =
    savePlanningWithUndo(budgetId, uiText(Res.string.budget_target_unsnoozed_notice, named(categoryName))) {
        planning.unsnoozeTarget(budgetId, categoryId)
    }

/** Budget targets set aside for one month each; a snooze for another month has no effect. */
internal interface TargetSnoozePlanning {
    val targetSnoozes: List<TargetSnooze>

    /** The categories whose target is snoozed in [month]; only the current month counts, so past snoozes have lapsed. */
    fun snoozedTargets(month: String): Set<String> =
        if (month == currentMonthId()) TargetSnooze.snoozedIn(targetSnoozes, month) else emptySet()

    suspend fun snoozeTarget(
        budgetId: String,
        categoryId: String,
        month: String,
    ): Boolean

    suspend fun unsnoozeTarget(
        budgetId: String,
        categoryId: String,
    ): Boolean
}

internal class TargetSnoozeState(
    private val stores: PlanningStoreAccess,
) : TargetSnoozePlanning {
    override var targetSnoozes by mutableStateOf<List<TargetSnooze>>(emptyList())
        private set

    override suspend fun snoozeTarget(
        budgetId: String,
        categoryId: String,
        month: String,
    ): Boolean = stores.writableStore(budgetId)?.save(TargetSnooze(categoryId, month)) != null

    override suspend fun unsnoozeTarget(
        budgetId: String,
        categoryId: String,
    ): Boolean = stores.writableStore(budgetId)?.deleteTargetSnooze(categoryId) != null

    fun observe(
        scope: CoroutineScope,
        store: PlanningStore,
    ) {
        scope.launch { store.targetSnoozes().collect { targetSnoozes = it } }
    }
}
