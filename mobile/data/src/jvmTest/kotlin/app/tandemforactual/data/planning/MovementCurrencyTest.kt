package app.tandemforactual.data.planning

import kotlin.test.Test
import kotlin.test.assertEquals

class MovementCurrencyTest {
    private val rates =
        listOf(
            ExchangeRate("EUR", "USD", "1.10", "2026-01-01"),
            ExchangeRate("EUR", "USD", "1.20", "2026-06-01"),
            ExchangeRate("USD", "CAD", "0", "2026-01-01"),
        )

    @Test
    fun eachMovementUsesTheRateOnItsDate() {
        val movements =
            mapOf(
                "eur" to
                    listOf(
                        AccountMovement("2025-12-15", 100_000, "Payroll"),
                        AccountMovement("2026-03-01", 100_000, "Payroll"),
                        AccountMovement("2026-07-01", -50_000),
                    ),
                "usd" to listOf(AccountMovement("2026-03-01", 70_000)),
                "budget" to listOf(AccountMovement("2026-03-01", 5_000)),
            )
        val converted = movementsIn("USD", movements, mapOf("eur" to "EUR", "usd" to "USD"), rates)
        assertEquals(
            mapOf(
                "eur" to
                    listOf(
                        AccountMovement("2025-12-15", 110_000, "Payroll"),
                        AccountMovement("2026-03-01", 110_000, "Payroll"),
                        AccountMovement("2026-07-01", -60_000),
                    ),
                "usd" to listOf(AccountMovement("2026-03-01", 70_000)),
                "budget" to listOf(AccountMovement("2026-03-01", 5_000)),
            ),
            converted.movements,
        )
        assertEquals(emptySet(), converted.missingRates)

        val dollars = mapOf("usd" to listOf(AccountMovement("2026-07-01", 120_000)))
        val back = movementsIn("EUR", dollars, mapOf("usd" to "USD"), rates)
        assertEquals(mapOf("usd" to listOf(AccountMovement("2026-07-01", 100_000))), back.movements)
    }

    @Test
    fun anAccountWithNoUsableRateIsLeftOutAndNamed() {
        val movements =
            mapOf(
                "gbp" to listOf(AccountMovement("2026-03-01", 100_000)),
                "cad" to listOf(AccountMovement("2026-03-01", 100_000)),
                "usd" to listOf(AccountMovement("2026-03-01", 2_500)),
            )
        val converted = movementsIn("USD", movements, mapOf("gbp" to "GBP", "cad" to "CAD"), rates)
        assertEquals(mapOf("usd" to listOf(AccountMovement("2026-03-01", 2_500))), converted.movements)
        assertEquals(setOf("GBP", "CAD"), converted.missingRates)
    }

    @Test
    fun anAccountWithNoCurrencySetIsTakenAsInThePlansCurrency() {
        val rrsp = mapOf("rrsp" to listOf(AccountMovement("2026-03-01", 700_000, "Payroll")))
        val withRate = rates + ExchangeRate("USD", "CAD", "1.37", "2026-01-01")
        val converted = movementsIn("CAD", rrsp, emptyMap(), withRate)
        assertEquals(rrsp, converted.movements)
        assertEquals(emptySet(), converted.missingRates)
    }
}
