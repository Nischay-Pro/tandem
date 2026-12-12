package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.ca.retirement.dpsp.Dpsp
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.eu.retirement.occupational.OccupationalPension
import app.tandemforactual.data.regions.eu.retirement.personal.PrivatePension
import app.tandemforactual.data.regions.india.retirement.epf.Epf
import app.tandemforactual.data.regions.india.retirement.eps.Eps
import app.tandemforactual.data.regions.uk.retirement.isa.Isa
import app.tandemforactual.data.regions.us.retirement.ira.Ira
import app.tandemforactual.data.regions.us.retirement.k401.K401
import kotlin.test.Test
import kotlin.test.assertEquals

class SavingsRateCurrencyTest {
    private val rates =
        listOf(
            ExchangeRate("USD", "EUR", "0.80", "2025-01-01"),
            ExchangeRate("USD", "EUR", "0.90", "2026-01-01"),
            ExchangeRate("USD", "PLN", "4.0", "2026-01-01"),
            ExchangeRate("EUR", "PLN", "4.3", "2026-01-01"),
        )

    @Test
    fun aSalaryInAnotherCurrencyIsComparedAndShownInTheBudgetsAtTheLatestRate() {
        val profiles =
            listOf(
                RetirementProfile(K401.id, salaryMinor = 10_000_000),
                RetirementProfile(OccupationalPension.id, salaryMinor = 8_000_000),
                RetirementProfile("gone", salaryMinor = 99_000_000),
            )
        val lookup = RetirementProgress.salary(profiles, RetirementTargets(), "EUR", rates)
        assertEquals(SalaryLookup(Salary(9_000_000, "EUR"), emptySet()), lookup)
    }

    @Test
    fun aSalaryWithNoRateIsLeftOutAndNamedNeverCountedOneForOne() {
        val dollars = RetirementProfile(K401.id, salaryMinor = 10_000_000)
        val both = listOf(dollars, RetirementProfile(PrivatePension.id, salaryMinor = 8_000_000))
        val withEuros = RetirementProgress.salary(both, RetirementTargets(), "EUR", emptyList())
        assertEquals(SalaryLookup(Salary(8_000_000, "EUR"), setOf("USD")), withEuros)
        val dollarsOnly = RetirementProgress.salary(listOf(dollars), RetirementTargets(), "EUR", emptyList())
        assertEquals(SalaryLookup(null, setOf("USD")), dollarsOnly)
    }

    @Test
    fun movementsAreInTheAccountsCurrencyElseThePlansEffectiveOne() {
        val profiles =
            listOf(
                RetirementProfile(OccupationalPension.id, accountIds = listOf("pl")),
                RetirementProfile(K401.id, accountIds = listOf("k")),
                RetirementProfile(PrivatePension.id, accountIds = listOf("eu")),
                RetirementProfile(Isa.id, accountIds = listOf("uk")),
                RetirementProfile("gone", accountIds = listOf("x")),
            )
        val movements =
            mapOf(
                "pl" to listOf(AccountMovement("2026-03-01", 500_000, "Payroll")),
                "k" to listOf(AccountMovement("2026-03-01", 100_000, "Payroll"), AccountMovement("2026-03-01", 50_000, "Employer match")),
                "eu" to listOf(AccountMovement("2026-03-01", 100_000)),
                "uk" to listOf(AccountMovement("2026-05-01", 100_000)),
                "x" to listOf(AccountMovement("2026-03-01", 100_000)),
                "other" to listOf(AccountMovement("2026-03-01", 100_000)),
            )
        val converted = RetirementProgress.countedMovements(profiles, movements, "PLN", mapOf("eu" to "EUR"), rates)
        assertEquals(
            mapOf(
                "pl" to listOf(AccountMovement("2026-03-01", 500_000, "Payroll")),
                "k" to listOf(AccountMovement("2026-03-01", 400_000, "Payroll"), AccountMovement("2026-03-01", 200_000, "Employer match")),
                "eu" to listOf(AccountMovement("2026-03-01", 430_000)),
            ),
            converted.movements,
        )
        assertEquals(setOf("GBP"), converted.missingRates)
        val rate = RetirementProgress.savingsRate(profiles, converted.movements, "2026-06-15", Salary(10_000_000, "PLN"))
        assertEquals(SavingsRate(1_330_000, 200_000, 10_000_000, "PLN"), rate)
        assertEquals(1_530, rate.basisPoints)
    }

    @Test
    fun epsDepositsAreTheEmployersInTheSavingsRate() {
        val profiles =
            listOf(RetirementProfile(Epf.id, accountIds = listOf("epf")), RetirementProfile(Eps.id, accountIds = listOf("eps")))
        val movements =
            mapOf(
                "epf" to
                    listOf(AccountMovement("2026-05-01", 180_000, "Payroll"), AccountMovement("2026-05-01", 55_000, "Employer share")),
                "eps" to
                    listOf(AccountMovement("2026-05-01", 125_000, "Payroll"), AccountMovement("2026-06-01", 208_300, "Employer share")),
            )
        val rate = RetirementProgress.savingsRate(profiles, movements, "2026-07-01", Salary(30_000_000, "INR"))
        assertEquals(SavingsRate(180_000, 388_300, 30_000_000, "INR"), rate)
        assertEquals(189, rate.basisPoints)
    }

    @Test
    fun dpspDepositsAreTheEmployersInTheSavingsRate() {
        val profiles =
            listOf(RetirementProfile(Rrsp.id, accountIds = listOf("rrsp")), RetirementProfile(Dpsp.id, accountIds = listOf("dpsp")))
        val movements =
            mapOf(
                "rrsp" to listOf(AccountMovement("2026-04-01", 400_000, "Payroll")),
                "dpsp" to
                    listOf(AccountMovement("2026-03-01", 300_000, "Payroll"), AccountMovement("2026-09-01", 200_000, "Profit sharing")),
            )
        val rate = RetirementProgress.savingsRate(profiles, movements, "2026-10-01", Salary(10_000_000, "CAD"))
        assertEquals(SavingsRate(400_000, 500_000, 10_000_000, "CAD"), rate)
        assertEquals(900, rate.basisPoints)
    }

    @Test
    fun a401kAtTheOverallCapThroughTheMatchShowsAFullBar() {
        val profile = RetirementProfile(K401.id, accountIds = listOf("k"))
        val years = mapOf(2026 to YearMovements(ownMinor = 2_000_000, employerMinor = 5_200_000))
        val room = RetirementRoom.forYear(K401, profile, 2026, years, 2026)
        assertEquals(PlanYearRoom(2_450_000, 2_000_000, 5_200_000, 0), room)
        assertEquals(2_450_000, RetirementRoom.barUsed(K401, room))
        assertEquals(300_000, RetirementRoom.barUsed(Ira, PlanYearRoom(700_000, 300_000, 100_000, 400_000)))
    }
}
