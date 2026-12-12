package app.tandemforactual.ui.feature.retirement

import app.tandemforactual.data.planning.RetirementTargets
import app.tandemforactual.data.store.BudgetDisplaySettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TargetsSalaryCurrencyTest {
    private val euros = BudgetDisplaySettings("EUR", "€", 2, "dot-comma", false, "after", true)
    private val yen = BudgetDisplaySettings("JPY", "¥", 0, "comma-dot", false, "before", false)

    @Test
    fun theSalaryFieldUsesTheBudgetsSettingsForTheBudgetsOwnCurrency() {
        assertSame(euros, salarySettings(euros, "EUR", "EUR"))
    }

    @Test
    fun aSalaryKeptInDollarsIsTypedInDollarsOnAEuroOrYenBudget() {
        val onEuros = salarySettings(euros, "USD", "EUR")
        assertEquals(BudgetDisplaySettings("USD", "$", 2, "dot-comma", false, "before", false), onEuros)
        val typed = typedTargets(RetirementTargets(), "15", "90000", onEuros, "USD")
        assertEquals(RetirementTargets(1_500, 9_000_000, salaryCurrency = "USD"), typed)
        val onYen = salarySettings(yen, "USD", "JPY")
        assertEquals(BudgetDisplaySettings("USD", "$", 2, "comma-dot", false, "before", false), onYen)
        val cents = typedTargets(RetirementTargets(), "15", "90000.50", onYen, "USD")
        assertEquals(RetirementTargets(1_500, 9_000_050, salaryCurrency = "USD"), cents)
    }

    @Test
    fun aCanadianSalaryShowsCanadianDollarsAndOtherCurrenciesTheirCode() {
        assertEquals(BudgetDisplaySettings("CAD", "CA$", 2, null, false, "before", false), salarySettings(null, "CAD", "USD"))
        assertEquals(BudgetDisplaySettings("PLN", "PLN", 2, null, false, "before", true), salarySettings(null, "PLN", "EUR"))
        assertEquals("PLN 3,000", planMoney(300_000, "PLN"))
        assertEquals("CA$3,000", planMoney(300_000, "CAD"))
    }
}
