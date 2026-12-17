package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.planning.CountingPlan
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.ui.MemoryCredentialStore
import app.tandemforactual.ui.core.format.platformCurrencyCode
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.newPlanningTestDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StoredCountingPlansTest {
    @Test
    fun widgetsAndTheAssistantReadTheBudgetsChoicesAndMonthStart(): Unit =
        runBlocking {
            val main = newPlanningTestDatabase()
            try {
                val keys = MemoryCredentialStore()
                val preferences = mapOf("monthStartDay" to "25")
                val actual = CountingPlan.actual(MonthStart(25, false), platformCurrencyCode())
                assertEquals(actual, StoredCountingPlans.read(main, keys, "b1", preferences))
                val planning = PlanningController(TandemApiClient(), { main }, PreferenceWriteLock(main), { 1_000L }) {}
                planning.keyring = PlanningKeyring(keys)
                planning.saveCountingOptions("b1", CountingOptions(cryptoInNetWorth = false))

                val plan = StoredCountingPlans.read(main, keys, "b1", preferences)
                assertEquals(actual.copy(options = CountingOptions(cryptoInNetWorth = false)), plan)
                assertEquals(actual, StoredCountingPlans.read(main, null, "b1", preferences))
            } finally {
                main.close()
            }
        }
}
