package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.TandemMobileSession
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlanningKeyReplaceableTest {
    @get:Rule
    val databases = TestDatabases()

    @Test
    fun aBudgetStillOpenWithActualsKeyCantReplaceThePlanningKey() {
        assertFalse(planningKeyReplaceable(ByteArray(32) { 7 }))
    }

    @Test
    fun aBudgetWithoutActualsKeyCanReplaceThePlanningKey() {
        assertTrue(planningKeyReplaceable(null))
        val session = TandemMobileSession(TandemApiClient(), databases.open(), { 1_000L })
        assertTrue(runBlocking { session.planning.canReplacePlanningKey(BUDGET) })
    }

    private companion object {
        const val BUDGET = "budget-1"
    }
}
