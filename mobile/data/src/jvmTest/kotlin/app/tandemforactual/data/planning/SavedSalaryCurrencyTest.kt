package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.eu.retirement.occupational.OccupationalPension
import app.tandemforactual.data.regions.us.retirement.k401.K401
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class SavedSalaryCurrencyTest {
    @Test
    fun theSalarysCurrencyIsSavedWithItAndOnlyWithASalary() {
        val saved = RetirementTargets(1_500, 10_000_000, salaryCurrency = "CAD")
        assertEquals(JsonPrimitive("CAD"), saved.toJson()["salaryCurrency"])
        assertEquals(saved, RetirementTargets.fromJson(saved.toJson()))
        val orphan = JsonObject(mapOf("salaryCurrency" to JsonPrimitive("CAD")))
        assertEquals(RetirementTargets(), RetirementTargets.fromJson(orphan))
    }

    @Test
    fun aSavedCanadianSalaryStaysCanadianWhenADollarPlanIsLinked() {
        val profiles = listOf(RetirementProfile(Rrsp.id, accountIds = listOf("rrsp")), RetirementProfile(K401.id, accountIds = listOf("k")))
        val targets = RetirementTargets(salaryMinor = 10_000_000, salaryCurrency = "CAD")
        assertEquals("USD", RetirementCurrencies.targetsCurrency(profiles, "USD", emptyMap()))
        assertEquals("CAD", RetirementCurrencies.targetsSalaryCurrency(targets, profiles, "USD", emptyMap()))
        val salary = RetirementCurrencies.salary(profiles, targets, "USD", emptyMap(), emptyList()).salary!!
        assertEquals(Salary(10_000_000, "CAD"), salary)

        val movements =
            mapOf(
                "rrsp" to listOf(AccountMovement("2026-04-01", 400_000, "Payroll")),
                "k" to listOf(AccountMovement("2026-04-01", 100_000, "Payroll")),
            )
        val rates = listOf(ExchangeRate("USD", "CAD", "1.25", "2026-01-01"))
        val converted = RetirementCurrencies.countedMovements(profiles, movements, salary.currency, "USD", emptyMap(), rates)
        val rate = RetirementProgress.savingsRate(profiles, converted.movements, "2026-07-01", salary)
        assertEquals(SavingsRate(525_000, 0, 10_000_000, "CAD"), rate)
        val noRate = RetirementCurrencies.countedMovements(profiles, movements, salary.currency, "USD", emptyMap(), emptyList())
        assertEquals(setOf("USD"), noRate.missingRates)
        val withoutDollars = RetirementProgress.savingsRate(profiles, noRate.movements, "2026-07-01", salary)
        assertEquals(SavingsRate(400_000, 0, 10_000_000, "CAD"), withoutDollars)

        val forCap = RetirementCurrencies.targetsSalaryIn("USD", profiles, targets, "USD", emptyMap(), rates)
        assertEquals(Salary(8_000_000, "USD"), forCap)
        assertNull(RetirementCurrencies.targetsSalaryIn("USD", profiles, targets, "USD", emptyMap(), emptyList()))
    }

    @Test
    fun aSavedDollarSalaryStaysInDollarsWhenAEuroPensionIsAdded() {
        val k401 = RetirementProfile(K401.id, accountIds = listOf("k"))
        val profiles = listOf(k401, RetirementProfile(OccupationalPension.id, accountIds = listOf("eu")))
        val targets = RetirementTargets(salaryMinor = 6_000_000, salaryCurrency = "USD")
        assertEquals("EUR", RetirementCurrencies.targetsCurrency(profiles, "EUR", emptyMap()))
        assertEquals("USD", RetirementCurrencies.targetsSalaryCurrency(targets, profiles, "EUR", emptyMap()))
        assertEquals(Salary(6_000_000, "USD"), RetirementCurrencies.salary(profiles, targets, "EUR", emptyMap(), emptyList()).salary)
        val forCap = RetirementCurrencies.targetsSalaryIn("USD", profiles, targets, "EUR", emptyMap(), emptyList())
        assertEquals(Salary(6_000_000, "USD"), forCap)
        val pay = RetirementRoom.k401Pay(k401, forCap)
        assertEquals(PlanPay(6_000_000, PaySource.YEARLY), pay)
    }
}
