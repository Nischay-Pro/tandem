package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.ca.retirement.dpsp.Dpsp
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.eu.retirement.occupational.OccupationalPension
import app.tandemforactual.data.regions.india.retirement.epf.Epf
import app.tandemforactual.data.regions.india.retirement.eps.Eps
import app.tandemforactual.data.regions.uk.retirement.isa.Isa
import app.tandemforactual.data.regions.us.retirement.ira.Ira
import app.tandemforactual.data.regions.us.retirement.k401.K401
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SavingsRateCurrencyTest {
    private val rates = listOf(ExchangeRate("USD", "EUR", "0.80", "2025-01-01"), ExchangeRate("USD", "EUR", "0.90", "2026-01-01"))

    private fun rateFor(
        profiles: List<RetirementProfile>,
        movements: Map<String, List<AccountMovement>>,
        targets: RetirementTargets,
        budget: String,
        accountCurrencies: Map<String, String> = emptyMap(),
    ): Pair<SavingsRate, Set<String>> {
        val lookup = RetirementCurrencies.salary(profiles, targets, budget, accountCurrencies, emptyList())
        val salary = lookup.salary!!
        val counted = RetirementCurrencies.countedMovements(profiles, movements, salary.currency, budget, accountCurrencies, emptyList())
        val rate = RetirementProgress.savingsRate(profiles, counted.movements, "2026-07-01", salary)
        return rate to lookup.missingRates + counted.missingRates
    }

    @Test
    fun plansInOneCurrencyNeedNoRateWhateverTheBudgetsCurrency() {
        val rrsp = listOf(RetirementProfile(Rrsp.id, accountIds = listOf("rrsp")))
        val deposit = mapOf("rrsp" to listOf(AccountMovement("2026-04-01", 400_000, "Payroll")))
        val canadian = rateFor(rrsp, deposit, RetirementTargets(salaryMinor = 8_000_000), "USD")
        assertEquals(SavingsRate(400_000, 0, 8_000_000, "CAD") to emptySet(), canadian)
        assertEquals(500, canadian.first.basisPoints)
        val salaried = rateFor(listOf(rrsp.single().copy(salaryMinor = 8_000_000)), deposit, RetirementTargets(), "USD")
        assertEquals(SavingsRate(400_000, 0, 8_000_000, "CAD") to emptySet(), salaried)

        val epf = listOf(RetirementProfile(Epf.id, accountIds = listOf("epf")))
        val pf = mapOf("epf" to listOf(AccountMovement("2026-05-01", 180_000, "Payroll")))
        val indian = rateFor(epf, pf, RetirementTargets(salaryMinor = 30_000_000), "USD")
        assertEquals(SavingsRate(180_000, 0, 30_000_000, "INR") to emptySet(), indian)
        assertEquals(60, indian.first.basisPoints)

        val isa = listOf(RetirementProfile(Isa.id, accountIds = listOf("isa")))
        val saved = mapOf("isa" to listOf(AccountMovement("2026-05-01", 250_000)))
        val british = rateFor(isa, saved, RetirementTargets(salaryMinor = 5_000_000), "USD")
        assertEquals(SavingsRate(250_000, 0, 5_000_000, "GBP") to emptySet(), british)
        assertEquals(500, british.first.basisPoints)

        val polish = listOf(RetirementProfile(OccupationalPension.id, accountIds = listOf("pl")))
        val zloty = mapOf("pl" to listOf(AccountMovement("2026-03-01", 500_000, "Payroll")))
        val pole = rateFor(polish, zloty, RetirementTargets(salaryMinor = 10_000_000), "EUR", mapOf("pl" to "PLN"))
        assertEquals(SavingsRate(500_000, 0, 10_000_000, "PLN") to emptySet(), pole)
    }

    @Test
    fun an401kMatchSalaryWorksOnABudgetInAnotherCurrency() {
        val k401 = listOf(RetirementProfile(K401.id, accountIds = listOf("k"), salaryMinor = 10_000_000))
        val payroll =
            mapOf("k" to listOf(AccountMovement("2026-03-01", 500_000, "Payroll"), AccountMovement("2026-03-01", 250_000, "Match")))
        val american = rateFor(k401, payroll, RetirementTargets(), "EUR")
        assertEquals(SavingsRate(500_000, 250_000, 10_000_000, "USD") to emptySet(), american)
        assertEquals(750, american.first.basisPoints)
        assertEquals(9_000_000, RetirementCurrencies.salaryIn(Salary(10_000_000, "USD"), "EUR", rates))
        assertEquals(10_000_000, RetirementCurrencies.salaryIn(Salary(10_000_000, "USD"), "USD", emptyList()))
        assertNull(RetirementCurrencies.salaryIn(Salary(10_000_000, "USD"), "EUR", emptyList()))
    }

    @Test
    fun plansInTwoCurrenciesAreComparedAndConvertedAtTheLatestRate() {
        val profiles =
            listOf(
                RetirementProfile(K401.id, accountIds = listOf("k", "pounds"), salaryMinor = 10_000_000),
                RetirementProfile(OccupationalPension.id, accountIds = listOf("eu"), salaryMinor = 9_500_000),
                RetirementProfile("gone", accountIds = listOf("x"), salaryMinor = 99_000_000),
            )
        val withRate = RetirementCurrencies.salary(profiles, RetirementTargets(), "EUR", emptyMap(), rates)
        assertEquals(SalaryLookup(Salary(9_500_000, "EUR"), emptySet()), withRate)
        val noRate = RetirementCurrencies.salary(profiles, RetirementTargets(), "EUR", emptyMap(), emptyList())
        assertEquals(SalaryLookup(Salary(10_000_000, "USD"), setOf("EUR")), noRate)

        val movements =
            mapOf(
                "k" to listOf(AccountMovement("2026-03-01", 100_000, "Payroll")),
                "pounds" to listOf(AccountMovement("2026-03-01", 100_000, "Payroll")),
                "eu" to listOf(AccountMovement("2026-03-01", 90_000)),
                "x" to listOf(AccountMovement("2026-03-01", 100_000)),
                "other" to listOf(AccountMovement("2026-03-01", 100_000)),
            )
        val tagged = mapOf("pounds" to "GBP")
        val converted = RetirementCurrencies.countedMovements(profiles, movements, "USD", "EUR", tagged, rates)
        assertEquals(
            mapOf("k" to listOf(AccountMovement("2026-03-01", 100_000, "Payroll")), "eu" to listOf(AccountMovement("2026-03-01", 100_000))),
            converted.movements,
        )
        assertEquals(setOf("GBP"), converted.missingRates)
        val rate = RetirementProgress.savingsRate(profiles, converted.movements, "2026-06-15", Salary(10_000_000, "USD"))
        assertEquals(SavingsRate(200_000, 0, 10_000_000, "USD"), rate)
        val without = RetirementCurrencies.countedMovements(profiles, movements, "USD", "EUR", tagged, emptyList())
        assertEquals(mapOf("k" to listOf(AccountMovement("2026-03-01", 100_000, "Payroll"))), without.movements)
        assertEquals(setOf("GBP", "EUR"), without.missingRates)
    }

    @Test
    fun theTargetsSalaryIsKeptInTheCurrencyThePlansShare() {
        val k401 = listOf(RetirementProfile(K401.id, accountIds = listOf("k")))
        val targets = RetirementTargets(salaryMinor = 9_000_000)
        val balances = mapOf("k" to 18_000_000L, "elsewhere" to 5_000_000L)
        listOf("EUR", "JPY").forEach { budget ->
            assertEquals("USD", RetirementCurrencies.targetsCurrency(k401, budget, emptyMap()))
            assertEquals(Salary(9_000_000, "USD"), RetirementCurrencies.salary(k401, targets, budget, emptyMap(), emptyList()).salary)
            val forCap = RetirementCurrencies.targetsSalaryIn("USD", k401, targets, budget, emptyMap(), emptyList())
            assertEquals(Salary(9_000_000, "USD"), forCap)
            val balance = RetirementCurrencies.balanceIn("USD", k401, balances, budget, emptyMap(), emptyList())
            assertEquals(ConvertedTotal(18_000_000, false, emptySet(), null), balance)
            assertEquals(SavingsMilestone(40, 200, 300), RetirementProgress.milestone(40, balance.totalMinor, 9_000_000))
        }
        val rrsp = listOf(RetirementProfile(Rrsp.id, accountIds = listOf("rrsp")))
        assertEquals("CAD", RetirementCurrencies.targetsCurrency(rrsp, "USD", emptyMap()))
        assertNull(RetirementCurrencies.targetsSalaryIn("USD", rrsp, RetirementTargets(), "USD", emptyMap(), emptyList()))
    }

    @Test
    fun plansInTwoCurrenciesKeepTheTargetsSalaryInTheBudgetsCurrency() {
        val pension = RetirementProfile(OccupationalPension.id, accountIds = listOf("eu"))
        val profiles = listOf(RetirementProfile(K401.id, accountIds = listOf("k")), pension)
        val targets = RetirementTargets(salaryMinor = 9_000_000)
        assertEquals("EUR", RetirementCurrencies.targetsCurrency(profiles, "EUR", emptyMap()))
        val forCap = RetirementCurrencies.targetsSalaryIn("USD", profiles, targets, "EUR", emptyMap(), rates)
        assertEquals(Salary(10_000_000, "USD"), forCap)
        assertNull(RetirementCurrencies.targetsSalaryIn("USD", profiles, targets, "EUR", emptyMap(), emptyList()))
        val balances = mapOf("k" to 1_000_000L, "eu" to 900_000L)
        val converted = RetirementCurrencies.balanceIn("EUR", profiles, balances, "EUR", emptyMap(), rates)
        assertEquals(ConvertedTotal(1_800_000, true, emptySet(), "2026-01-01"), converted)
        val missing = RetirementCurrencies.balanceIn("EUR", profiles, balances, "EUR", emptyMap(), emptyList())
        assertEquals(ConvertedTotal(900_000, false, setOf("USD"), null), missing)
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
