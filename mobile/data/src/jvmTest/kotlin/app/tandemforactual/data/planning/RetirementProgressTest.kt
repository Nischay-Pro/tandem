package app.tandemforactual.data.planning

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import app.tandemforactual.data.regions.uk.retirement.isa.Isa
import app.tandemforactual.data.regions.us.retirement.hsa.Hsa
import app.tandemforactual.data.regions.us.retirement.ira.Ira
import app.tandemforactual.data.regions.us.retirement.k401.K401
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class RetirementProgressTest {
    @Test
    fun theBandFollowsTheShownPercent() {
        assertEquals(OutlookBand.ON_TRACK, RetirementProgress.band(100))
        assertEquals(OutlookBand.ON_TRACK, RetirementProgress.band(RetirementProgress.ON_TRACK_PERCENT))
        assertEquals(OutlookBand.CLOSE, RetirementProgress.band(84))
        assertEquals(OutlookBand.CLOSE, RetirementProgress.band(RetirementProgress.CLOSE_PERCENT))
        assertEquals(OutlookBand.NEEDS_ATTENTION, RetirementProgress.band(59))
        assertEquals(OutlookBand.NEEDS_ATTENTION, RetirementProgress.band(0))
        val simulation = RetirementSimulation(listOf(40), listOf(0), listOf(0), listOf(0), listOf(0), listOf(0), 0.846, 2_000, null)
        assertEquals(85, RetirementProgress.percent(simulation))
    }

    private fun scenario(savings: Long) = RetirementScenario(60, 65, 66, savings, 0, 120_000, emptyList(), 250, 0, 250)

    @Test
    fun theWhatIfSavesARoundAmountMoreAndReportsTheChange() {
        assertEquals(35_000, RetirementProgress.extraMonthlyStep(4_000_000))
        assertEquals(5_000, RetirementProgress.extraMonthlyStep(0))
        assertEquals(SavingWhatIf(5_000, 100), RetirementProgress.whatIf(scenario(0), 0))
        assertNull(RetirementProgress.whatIf(scenario(0), 100))
        assertNull(RetirementProgress.whatIf(scenario(1_000_000), 99))
    }

    private val salaried = RetirementProfile(K401.id, accountIds = listOf("k"), salaryMinor = 10_000_000)
    private val today = "2026-06-15"

    @Test
    fun theSavingsRateAddsYoursAndYourEmployersAgainstSalary() {
        val profiles =
            listOf(
                salaried,
                RetirementProfile(Ira.id, accountIds = listOf("i"), salaryMinor = 4_000_000),
                RetirementProfile(Hsa.id, accountIds = listOf("k")),
                RetirementProfile(Hsa.id),
                RetirementProfile(Isa.id, accountIds = listOf("u")),
                RetirementProfile("gone", accountIds = listOf("x"), salaryMinor = 99_000_000),
            )
        val movements =
            mapOf(
                "k" to
                    listOf(
                        AccountMovement("2026-01-15", 500_000, "Payroll"),
                        AccountMovement("2026-01-15", 250_000, "Employer match"),
                        AccountMovement("2025-12-15", 700_000, "Payroll"),
                    ),
                "i" to listOf(AccountMovement("2026-04-01", 300_000)),
                "u" to listOf(AccountMovement("2026-05-01", 900_000)),
            )
        val lookup = RetirementCurrencies.salary(profiles, RetirementTargets(), "EUR", emptyMap(), emptyList())
        assertEquals(SalaryLookup(Salary(10_000_000, "USD"), emptySet()), lookup)
        val salary = lookup.salary!!
        val counted = RetirementCurrencies.countedMovements(profiles, movements, salary.currency, "EUR", emptyMap(), emptyList())
        assertEquals(setOf("GBP"), counted.missingRates)
        val rate = RetirementProgress.savingsRate(profiles, counted.movements, today, salary)
        assertEquals(SavingsRate(800_000, 250_000, 10_000_000, "USD"), rate)
        assertEquals(1_050, rate.basisPoints)
    }

    @Test
    fun theSavingsRateUsesThePlanYearAndNeedsASalary() {
        val isa = RetirementProfile(Isa.id, accountIds = listOf("u"))
        val movements = mapOf("u" to listOf(AccountMovement("2025-05-01", 100_000), AccountMovement("2025-03-01", 999)))
        val targets = RetirementTargets(salaryMinor = 5_000_000)
        val entered = RetirementCurrencies.salary(listOf(salaried, isa), targets, "GBP", emptyMap(), emptyList()).salary!!
        assertEquals(Salary(5_000_000, "GBP"), entered)
        val rate = RetirementProgress.savingsRate(listOf(salaried, isa), movements, "2026-02-10", entered)
        assertEquals(SavingsRate(100_000, 0, 5_000_000, "GBP"), rate)
        assertEquals(200, rate.basisPoints)
        assertEquals(0, RetirementProgress.savingsRate(listOf(salaried), emptyMap(), today, Salary(10_000_000, "USD")).basisPoints)
        listOf(listOf(salaried.copy(salaryMinor = null)), listOf(salaried.copy(salaryMinor = 0)), emptyList()).forEach {
            assertNull(RetirementCurrencies.salary(it, RetirementTargets(), "USD", emptyMap(), emptyList()).salary)
        }
    }

    @Test
    fun milestonesRunStraightBetweenTheRuleOfThumbAges() {
        assertNull(RetirementProgress.milestoneTarget(18))
        assertNull(RetirementProgress.milestoneTarget(22))
        assertEquals(12, RetirementProgress.milestoneTarget(23))
        assertEquals(100, RetirementProgress.milestoneTarget(30))
        assertEquals(200, RetirementProgress.milestoneTarget(35))
        assertEquals(300, RetirementProgress.milestoneTarget(40))
        assertEquals(700, RetirementProgress.milestoneTarget(55))
        assertEquals(885, RetirementProgress.milestoneTarget(63))
        assertEquals(1_000, RetirementProgress.milestoneTarget(67))
        assertEquals(1_000, RetirementProgress.milestoneTarget(80))
    }

    @Test
    fun aMilestoneNeedsAnAgeAndASalary() {
        assertEquals(SavingsMilestone(40, 300, 300), RetirementProgress.milestone(40, 15_000_000, 5_000_000))
        assertEquals(SavingsMilestone(70, 0, 1_000), RetirementProgress.milestone(70, -100, 5_000_000))
        assertNull(RetirementProgress.milestone(null, 15_000_000, 5_000_000))
        assertNull(RetirementProgress.milestone(20, 15_000_000, 5_000_000))
        assertNull(RetirementProgress.milestone(40, 15_000_000, null))
        assertNull(RetirementProgress.milestone(40, 15_000_000, 0))
    }

    @Test
    fun theTargetsAreOneRecordWithSensibleDefaults(): Unit =
        runBlocking {
            assertEquals(RetirementTargets(1_500, null, false), RetirementTargets.fromJson(JsonObject(emptyMap())))
            val odd = JsonObject(mapOf("targetSavingsRateBasisPoints" to JsonPrimitive(20_000), "salaryMinor" to JsonPrimitive(-5)))
            assertEquals(RetirementTargets(10_000, null, false), RetirementTargets.fromJson(odd))
            assertNull(RetirementTargets().toJson()["salaryMinor"])
            val database = openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                val store = PlanningStore(database.planningRecordDao(), "b", PlanningCipher(PlanningCipher.newKey())) { 1L }
                assertEquals(RetirementTargets(), store.retirementTargets().first())
                val targets = RetirementTargets(1_200, 6_000_000, hideMilestones = true)
                store.saveRetirementTargets(targets)
                assertEquals(targets, store.retirementTargets().first())
                assertEquals(JsonPrimitive(1_200), store.find(RetirementTargets.ID)?.get("targetSavingsRateBasisPoints"))
            } finally {
                database.close()
            }
        }
}
