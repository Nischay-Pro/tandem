package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.settings
import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.ui.MemoryCredentialStore
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.newPlanningTestDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AddRegionTest {
    @Test
    fun anEuCountryOutsideTheEuroSavesTheEu(): Unit =
        runBlocking {
            val database = newPlanningTestDatabase()
            try {
                val planning = PlanningController(TandemApiClient(), { database }, PreferenceWriteLock(database), { 1_000L }) {}
                planning.keyring = PlanningKeyring(MemoryCredentialStore())
                planning.addRegion("b1", Region.PL)

                val saved = planning.writableStore("b1")!!.settings().first()
                assertEquals(listOf("EU"), saved.regions)
            } finally {
                database.close()
            }
        }
}
