package app.tandemforactual.ui

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.PensionEstimate
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.RetirementTargets
import app.tandemforactual.data.planning.SpouseBenefit
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.clearRetirementSetup
import app.tandemforactual.ui.core.session.planning.retirementTargets
import app.tandemforactual.ui.core.session.planning.saveRetirementTargets
import app.tandemforactual.ui.core.session.setReadOnlyMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RetirementClearTest {
    @get:Rule
    val databases = TestDatabases()

    private val session = TandemMobileSession(TandemApiClient(), databases.open(), { 1_000L })
    private val observing = databases.scope()
    private val planning get() = session.planning
    private val profile = RetirementProfile(Rrsp.id)
    private val pension = PensionEstimate("cpp", 81_400, 65)
    private val targets = RetirementTargets(targetSavingsRateBasisPoints = 1_500, salaryMinor = 8_500_000)

    private fun setUp() {
        with(planning) { observing.observe(BUDGET) }
        runBlocking {
            planning.saveRetirementProfile(BUDGET, profile)
            planning.savePensionEstimates(BUDGET, mapOf(pension.pensionId to pension))
            planning.saveSpouseBenefit(BUDGET, SpouseBenefit(63_480, 1968))
            planning.saveRetirementSetup(BUDGET, listOf("CA"), listOf(profile), MaritalStatus.MARRIED)
            planning.saveRetirementTargets(BUDGET, targets)
            waitFor { isSetUp() && planning.spouseBenefit != null }
        }
    }

    private fun isSetUp() =
        planning.retirementProfiles == listOf(profile) &&
            planning.pensionEstimates == listOf(pension) &&
            planning.maritalStatus == MaritalStatus.MARRIED

    private suspend fun waitFor(done: () -> Boolean) = withTimeout(5_000) { while (!done()) delay(10) }

    @Test
    fun clearingTheSetupReturnsToItsStartAndTheNoticeBringsItBack() {
        setUp()
        runBlocking {
            assertTrue(session.clearRetirementSetup(BUDGET))
            waitFor {
                planning.retirementProfiles.isEmpty() &&
                    planning.pensionEstimates.isEmpty() &&
                    planning.spouseBenefit == null &&
                    planning.maritalStatus == null
            }
            assertNull(planning.maritalStatus)
            assertEquals(RetirementTargets(), planning.retirementTargets(BUDGET).first())

            val undo = session.transactions.undoNotice!!.undo!!
            undo.invoke()
            waitFor { isSetUp() }
            assertEquals(listOf(profile), planning.retirementProfiles)
            assertEquals(listOf(pension), planning.pensionEstimates)
            assertEquals(MaritalStatus.MARRIED, planning.maritalStatus)
            assertEquals(targets, planning.retirementTargets(BUDGET).first())
        }
    }

    @Test
    fun aReadOnlyBudgetKeepsTheSetup() {
        setUp()
        session.setReadOnlyMode(true)
        runBlocking { assertFalse(session.clearRetirementSetup(BUDGET)) }
        assertNotNull(session.transactions.undoNotice)
        assertEquals(listOf(profile), planning.retirementProfiles)
    }

    private companion object {
        const val BUDGET = "b1"
    }
}
