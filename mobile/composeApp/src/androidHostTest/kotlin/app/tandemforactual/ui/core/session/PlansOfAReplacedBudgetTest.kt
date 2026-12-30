package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.UnlockedWriteLock
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.app.shell.keepNamesOfSavedBudgets
import app.tandemforactual.ui.core.CACHED_BUDGET_CATALOG_KEY
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.decodeCachedBudgetCatalog
import app.tandemforactual.ui.core.state.encodeCachedBudgetCatalog
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private const val BUDGET_ID = "budget-1"

@RunWith(RobolectricTestRunner::class)
class PlansOfAReplacedBudgetTest {
    @get:Rule
    val databases = TestDatabases()

    private val main = databases.open()
    private val vaultDatabase = databases.open()
    private var held = true

    private val vault =
        object : EncryptedBudgetVault {
            override fun hasStore(budgetId: String) = held && budgetId == BUDGET_ID

            override suspend fun open(
                budgetId: String,
                password: String,
            ): TandemDatabase = vaultDatabase

            override suspend fun create(
                budgetId: String,
                password: String,
            ): PendingEncryptedBudget = error("Nothing is replaced")

            override fun delete(budgetId: String) {
                held = false
            }

            override fun deleteAll() = delete(BUDGET_ID)
        }

    private fun session() = databases.track(TandemMobileSession(TandemApiClient(), main, { 2_000L }, budgetVault = vault))

    @Test
    fun aLockedVaultWithOnlyPlansKeepsItsNameAfterARestartUntilItIsRemoved() =
        runBlocking {
            val before = session()
            before.bindEncryptedBudgetDatabase(BUDGET_ID, vaultDatabase)
            PlanningStore(
                vaultDatabase.planningRecordDao(),
                BUDGET_ID,
                { before.planning.keyring.cipherFor(BUDGET_ID) },
                UnlockedWriteLock,
            ) { 1_000L }.put("goal-1", SavingsGoal.TYPE, JsonObject(emptyMap()))
            val household = BudgetCatalogItem(BUDGET_ID, "Household", true)
            val gone = BudgetCatalogItem("budget-gone", "Old flat", false)
            val names = encodeCachedBudgetCatalog(listOf(household, gone))
            AppPreferencesStore(main).putValue(CACHED_BUDGET_CATALOG_KEY, names)
            before.bindEncryptedBudgetDatabase(BUDGET_ID, null)

            val restarted = session()
            val state = AppState().apply { cachedBudgetCatalogJson = names }

            fun shown() = decodeCachedBudgetCatalog(state.cachedBudgetCatalogJson)
            state.keepNamesOfSavedBudgets(restarted)

            assertEquals(listOf(household), shown())
            val opened = vault.open(BUDGET_ID, "secret")
            assertNotNull(opened.planningRecordDao().find(BUDGET_ID, "goal-1"))

            vault.delete(BUDGET_ID)
            state.keepNamesOfSavedBudgets(restarted)
            assertEquals(emptyList(), shown())
        }
}
