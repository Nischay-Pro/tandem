package app.tandemforactual.ui.core.session

import androidx.room3.useWriterConnection
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.BudgetNeed
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.UnlockedWriteLock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Rule
import org.junit.rules.Timeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Plans follow an old copy into the new budget's own vault, and only once that vault is saved. */
@RunWith(RobolectricTestRunner::class)
class EarlierCopyVaultTest {
    @get:Rule
    val limit: Timeout = Timeout.seconds(120)

    @Test
    fun plansMoveIntoTheNewBudgetsVault() =
        withVault {
            assertEquals(EncryptedBudgetUnlockResult.UNLOCKED, unlock())

            assertEquals("Holiday", goalName(vault.saved(), "budget-1"))
            assertNull(goalName(main, BEFORE))
            assertNotNull(session.earlierCopies.question)
        }

    @Test
    fun aVaultThatIsThrownAwayTakesNoPlansWithIt() =
        withVault {
            vault.commitFails = true

            unlock()

            assertEquals("Holiday", goalName(main, BEFORE))
            assertNull(session.earlierCopies.question)
        }

    @Test
    fun aSyncWithoutTheNewBudgetsVaultMovesNoPlans() =
        withVault {
            session.synchronize("budget-1", SEALED_COPY_PASSWORD)

            assertEquals("Holiday", goalName(main, BEFORE))
            assertEquals(0, main.planningRecordDao().allMessages("budget-1").size)
            assertEquals(listOf(BudgetNeed.PLAN), session.markedEarlierCopies().map { it.need })
        }

    @Test
    fun aWrongPasswordMovesNothing() =
        withVault {
            unlock("not the password")

            assertEquals("Holiday", goalName(main, BEFORE))
            assertNull(session.earlierCopies.question)
        }

    @Test
    fun aMoveCutShortFinishesLaterWithoutDoubling() =
        withVault {
            main.run("CREATE TRIGGER cut BEFORE DELETE ON planning_messages BEGIN SELECT RAISE(ABORT, 'cut'); END")
            // Stops as the app would by dying here, after the vault has the plans.
            runCatching { unlock() }
            assertEquals("Holiday", goalName(vault.saved(), "budget-1"))
            assertEquals("Holiday", goalName(main, BEFORE))
            val arrived =
                vault
                    .saved()
                    .planningRecordDao()
                    .allMessages("budget-1")
                    .size

            main.run("DROP TRIGGER cut")
            session.synchronize("budget-1", SEALED_COPY_PASSWORD)

            assertNull(goalName(main, BEFORE))
            assertEquals("Holiday", goalName(vault.saved(), "budget-1"))
            assertEquals(
                arrived,
                vault
                    .saved()
                    .planningRecordDao()
                    .allMessages("budget-1")
                    .size,
            )
        }

    private fun withVault(check: suspend VaultScene.() -> Unit) =
        runBlocking {
            val main = newDatabase()
            val vault = RoomVault()
            try {
                val repository = LocalBudgetRepository(main) { 1_000L }
                AppPreferencesStore(main).putValue(AppPreferencesStore.ACTIVE_SERVER_KEY, firstOwner)
                repository.saveEarlierBudget()
                val session =
                    TandemMobileSession(
                        TandemApiClient(http = EncryptedActualServer().http, budgetFiles = OldCopy()),
                        main,
                        { 1_000L },
                        memoryCredentialStore(storedSession(FIRST_SERVER, FIRST_PRINCIPAL)),
                        budgetVault = vault,
                    )
                val scene = VaultScene(session, main, vault)
                scene.goals(main, BEFORE).put("goal-1", SavingsGoal.TYPE, JsonObject(mapOf("name" to JsonPrimitive("Holiday"))))
                session.restoreStoredSession()
                session.loadCachedBudgets()
                scene.check()
                session.stopWork()
            } finally {
                main.close()
            }
        }
}

private suspend fun TandemDatabase.run(sql: String) = useWriterConnection { connection -> connection.usePrepared(sql) { it.step() } }

private class VaultScene(
    val session: TandemMobileSession,
    val main: TandemDatabase,
    val vault: RoomVault,
) {
    suspend fun unlock(password: String = SEALED_COPY_PASSWORD) = session.unlockEncryptedBudget(vault, "budget-1", password)

    fun goals(
        database: TandemDatabase,
        budgetId: String,
    ) = PlanningStore(database.planningRecordDao(), budgetId, { session.planning.keyring.cipherFor(budgetId) }, UnlockedWriteLock) {
        1_000L
    }

    suspend fun goalName(
        database: TandemDatabase,
        budgetId: String,
    ): String? = (goals(database, budgetId).find("goal-1")?.get("name") as? JsonPrimitive)?.content
}

/** A vault whose database is its own file, kept only once committed. */
private class RoomVault : EncryptedBudgetVault {
    var commitFails = false
    private var committed: TandemDatabase? = null

    fun saved(): TandemDatabase = checkNotNull(committed)

    override fun hasStore(budgetId: String) = committed != null

    override suspend fun open(
        budgetId: String,
        password: String,
    ): TandemDatabase? = committed.takeIf { password == SEALED_COPY_PASSWORD }

    override suspend fun create(
        budgetId: String,
        password: String,
    ): PendingEncryptedBudget {
        val created = newDatabase()
        return object : PendingEncryptedBudget {
            override val database = created

            override suspend fun commit() {
                check(!commitFails) { "The vault can't be saved" }
                committed = created
            }

            override suspend fun discard() = Unit
        }
    }

    override fun delete(budgetId: String) = Unit

    override fun deleteAll() = Unit
}
