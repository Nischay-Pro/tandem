package app.tandemforactual.ui.core.ui

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.planning.save
import app.tandemforactual.data.planning.savingsGoals
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.setReadOnlyMode
import app.tandemforactual.ui.newPlanningTestDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SavingsGoalUndoTest {
    private val goal = SavingsGoal("g1", "Holiday", 50_000, "USD", "2027-06-01", categoryId = "cat", shared = false)

    private fun withSession(block: suspend (TandemMobileSession) -> Unit): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                block(TandemMobileSession(TandemApiClient(), database, { 100L }))
            } finally {
                database.close()
            }
        }

    @Test
    fun undoingADeleteRestoresTheGoalExactlyAndRedoDeletesItAgain() =
        listOf(goal, goal.copy(id = "g2", shared = true)).forEach { saved ->
            withSession { session ->
                val store = checkNotNull(session.planning.planningStore(BUDGET))
                store.save(saved)

                session.saveGoalWithUndo(BUDGET, saved, delete = true)
                assertEquals(emptyList(), store.savingsGoals().first())
                checkNotNull(session.transactions.undoNotice?.undo).invoke()
                assertEquals(listOf(saved), store.savingsGoals().first())
                checkNotNull(session.transactions.undoNotice?.undo).invoke()
                assertEquals(emptyList(), store.savingsGoals().first())
                checkNotNull(session.transactions.undoNotice?.undo).invoke()
                assertEquals(listOf(saved), store.savingsGoals().first())
            }
        }

    @Test
    fun aReadOnlyBudgetKeepsTheGoal() =
        withSession { session ->
            val store = checkNotNull(session.planning.planningStore(BUDGET))
            store.save(goal)
            session.setReadOnlyMode(true)

            session.saveGoalWithUndo(BUDGET, goal, delete = true)
            assertEquals(listOf(goal), store.savingsGoals().first())
        }

    private companion object {
        const val BUDGET = "b1"
    }
}
