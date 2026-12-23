package app.tandemforactual.ui.core.session

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.claimBudgets
import app.tandemforactual.data.store.serverIdentity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Which copies a saved server no longer lists may still show, whichever server is signed in to. */
@RunWith(RobolectricTestRunner::class)
class UnlistedSavedServerCopyTest {
    private val database: TandemDatabase = newDatabase()

    @Test
    fun aCopyOfTheSavedServersOwnShows() =
        withCopyClaimedBy({ it.owner }) { rig ->
            assertEquals(listOf("old"), rig.session.unlistedSavedServerCopies().map { it.budget.budgetId })
        }

    @Test
    fun anotherPersonsCopyOnTheSameSavedServerDoesNot() =
        withCopyClaimedBy({ serverIdentity(it.serverUrl, "actual:someone-else") }) { rig ->
            assertEquals(emptyList(), rig.session.unlistedSavedServerCopies())
        }

    private fun withCopyClaimedBy(
        owner: (SavedServer) -> String,
        check: suspend (SavedServerRig) -> Unit,
    ) = runBlocking {
        val rig = SavedServerRig(database)
        rig.session.addServerWithPassword(SECOND_SERVER, "secret", "Phone", emptyMap())
        LocalBudgetRepository(database) { 1_000L }.applyFullSnapshot("old", "generation-1", "cursor-1", null, emptyList())
        rig.preferences().claimBudgets(owner(rig.session.savedServers.single()), listOf("old"))
        try {
            check(rig)
        } finally {
            database.close()
        }
    }
}
