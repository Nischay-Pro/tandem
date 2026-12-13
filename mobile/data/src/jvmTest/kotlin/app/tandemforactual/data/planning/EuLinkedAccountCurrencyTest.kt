package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.eu.retirement.occupational.OccupationalPension
import app.tandemforactual.data.regions.eu.retirement.personal.PrivatePension
import app.tandemforactual.data.regions.us.retirement.k401.K401
import kotlin.test.Test
import kotlin.test.assertEquals

class EuLinkedAccountCurrencyTest {
    private val tagged = mapOf("eur" to "EUR")
    private val rates = listOf(ExchangeRate("PLN", "EUR", "0.20", "2025-01-01"), ExchangeRate("PLN", "EUR", "0.25", "2026-01-01"))
    private val profiles = listOf(RetirementProfile(OccupationalPension.id, accountIds = listOf("eur", "pln"), salaryMinor = 5_000_000))
    private val movements =
        mapOf(
            "eur" to listOf(AccountMovement("2026-03-01", 100_000)),
            "pln" to listOf(AccountMovement("2025-06-01", 500_000), AccountMovement("2026-03-01", 400_000)),
        )
    private val balances = mapOf("eur" to 1_000_000L, "pln" to 2_000_000L)

    @Test
    fun anAccountWithNoCurrencyIsInTheBudgetsForAPlanWithoutOne() {
        listOf(OccupationalPension, PrivatePension).forEach { plan ->
            assertEquals(mapOf("eur" to "EUR", "pln" to "PLN"), plan.accountCurrencies(listOf("eur", "pln"), "PLN", tagged))
        }
        assertEquals(mapOf("k" to "USD", "eur" to "EUR"), K401.accountCurrencies(listOf("k", "eur"), "PLN", tagged))
    }

    @Test
    fun budgetCurrencyMovementsAndBalancesAreConvertedIntoThePlansCurrency() {
        val salary = RetirementCurrencies.salary(profiles, RetirementTargets(), "PLN", tagged, rates)
        assertEquals(SalaryLookup(Salary(5_000_000, "EUR"), emptySet()), salary)
        val counted = RetirementCurrencies.countedMovements(profiles, movements, "EUR", "PLN", tagged, rates)
        val converted =
            mapOf(
                "eur" to listOf(AccountMovement("2026-03-01", 100_000)),
                "pln" to listOf(AccountMovement("2025-06-01", 100_000), AccountMovement("2026-03-01", 100_000)),
            )
        assertEquals(ConvertedMovements(converted, emptySet()), counted)
        val rate = RetirementProgress.savingsRate(profiles, counted.movements, "2026-07-01", salary.salary!!)
        assertEquals(SavingsRate(200_000, 0, 5_000_000, "EUR"), rate)
        assertEquals(400, rate.basisPoints)
        val balance = RetirementCurrencies.balanceIn("EUR", profiles, balances, "PLN", tagged, rates)
        assertEquals(ConvertedTotal(1_500_000, true, emptySet(), "2026-01-01"), balance)
    }

    @Test
    fun budgetCurrencyAccountsWithoutARateAreLeftOutAndNamed() {
        val counted = RetirementCurrencies.countedMovements(profiles, movements, "EUR", "PLN", tagged, emptyList())
        assertEquals(ConvertedMovements(mapOf("eur" to listOf(AccountMovement("2026-03-01", 100_000))), setOf("PLN")), counted)
        val balance = RetirementCurrencies.balanceIn("EUR", profiles, balances, "PLN", tagged, emptyList())
        assertEquals(ConvertedTotal(1_000_000, false, setOf("PLN"), null), balance)
    }
}
