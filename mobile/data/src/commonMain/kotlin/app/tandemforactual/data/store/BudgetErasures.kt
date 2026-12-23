package app.tandemforactual.data.store

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

private val erasures = MutableStateFlow(0)

/** How often this process erased every budget. What began before the last time must not read or write one any more. */
val budgetErasures: StateFlow<Int> = erasures.asStateFlow()

fun noteBudgetErasure() = erasures.update { it + 1 }

/** Ends work on a budget that was erased meanwhile, without anything to report or try again. */
class BudgetsErasedException : CancellationException("Every budget on this device was erased")

/** Fails when every budget was erased since [budgetErasures] was [began]. */
fun stopIfErasedSince(began: Int) {
    if (budgetErasures.value != began) throw BudgetsErasedException()
}
