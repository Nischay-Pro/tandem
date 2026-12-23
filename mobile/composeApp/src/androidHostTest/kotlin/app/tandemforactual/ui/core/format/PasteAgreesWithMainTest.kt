package app.tandemforactual.ui.core.format

import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.STORED_AMOUNT_DIGITS
import app.tandemforactual.ui.design.templates.NumberFieldSpec
import app.tandemforactual.ui.design.templates.NumberKind
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PasteAgreesWithMainTest {
    private val formats = listOf("comma-dot", "dot-comma", "space-comma", "apostrophe-dot", "comma-dot-in")

    private fun settings(
        format: String,
        digits: Int,
    ) = BudgetDisplaySettings("USD", "$", digits, format, false, "before", false)

    private fun samples(
        settings: BudgetDisplaySettings,
        separators: DecimalSeparators,
        random: Random,
    ): List<String> {
        val texts = mutableListOf<String>()
        repeat(400) {
            val hundredths =
                random.nextLong(0, 10_000_000_000L) / (if (random.nextBoolean()) 1 else 1000) * (if (random.nextInt(10) == 0) -1 else 1)
            val base = formatAmount(hundredths, settings)
            texts +=
                listOf(
                    base,
                    formatCurrency(hundredths, settings),
                    base.replace(separators.grouping.toString(), ""),
                    base.replace('\u2019', '\''),
                    base.replace("-", "\u2212"),
                    "$base\n",
                    " $base",
                    base.map { if (it in '0'..'9') '\u0660' + (it - '0') else it }.joinToString(""),
                    base.map { if (it in '0'..'9') '\u0966' + (it - '0') else it }.joinToString(""),
                )
        }
        return texts
    }

    private fun pastedUnits(
        text: String,
        separators: DecimalSeparators,
        digits: Int,
    ): Pair<String?, Long?> {
        val spec = NumberFieldSpec(NumberKind.MONEY, digits, negative = true)
        val pasted = (parsePastedNumber(text, separators, spec.pasteLimits) as? PastedNumber.Value)?.text
        return pasted to pasted?.plainNumberToUnits(STORED_AMOUNT_DIGITS)
    }

    @Test
    fun moneyPasteReadsEveryFormattedAmountAsMainDoes() {
        val random = Random(1)
        val cases = formats.flatMap { format -> listOf(0, 2).map { format to it } }
        cases.forEach { (format, digits) ->
            val budget = settings(format, digits)
            val separators = budgetSeparators(format)
            samples(budget, separators, random).forEach { text ->
                val (pasted, units) = pastedUnits(text, separators, digits)
                assertEquals(parseAmountMinorUnits(text, budget), units, "$format/$digits '$text'")
                assertTrue(pasted == null || pasted.all { it in "0123456789.-" }, "$format '$text' -> '$pasted'")
            }
        }
    }

    @Test
    fun moneyPasteRefusesWhatMainRefuses() {
        formats.forEach { format ->
            val budget = settings(format, 2)
            val separators = budgetSeparators(format)
            listOf("1e3", "+5", "5-", "--5", "-", ".", "", "1,2,3", "12,34", "1 5").forEach { text ->
                val main = parseAmountMinorUnits(text, budget)
                val pasted = (parsePastedNumber(text, separators, NumberLimits(15, 2, true)) as? PastedNumber.Value)?.text
                if (main == null) assertEquals(null, pasted, "$format '$text'")
            }
        }
    }
}
