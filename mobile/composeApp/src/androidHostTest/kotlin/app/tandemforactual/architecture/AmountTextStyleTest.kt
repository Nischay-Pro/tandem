package app.tandemforactual.architecture

import com.lemonappdev.konsist.api.Konsist
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail

/** Every money amount drawn as text uses equal-width figures. There is no allowlist. */
class AmountTextStyleTest {
    @Test
    fun moneyTextUsesTabularFigures() {
        val violations =
            Konsist
                .scopeFromProduction("composeApp")
                .files
                .filter { "/src/commonMain/" in it.path }
                .flatMap { file -> AmountTextScanner.violations(file.text).map { "${file.path.substringAfter("/kotlin/")}:$it" } }
        if (violations.isNotEmpty()) {
            fail(
                "Money drawn without tabular figures; add tabularTextStyle or withTabularFigures():\n" +
                    violations.sorted().joinToString("\n"),
            )
        }
    }

    @Test
    fun scannerFlagsOnlyUnstyledMoney() {
        val unstyled =
            """
            fun Row(state: AppState) {
                val left = state.maskedCurrency(5)
                Text(
                    left,
                    color = palette.text,
                )
            }
            """.trimIndent()
        val styled =
            """
            fun Row(state: AppState) {
                // Text(state.maskedCurrency(5))
                Text(state.maskedCurrency(5), style = tabularTextStyle)
                Text("(" + formatDate(date) + ")", style = TandemTextStyles.caption)
                Text(text = label, color = palette.muted)
            }
            """.trimIndent()
        assertEquals(listOf(3), AmountTextScanner.violations(unstyled))
        assertEquals(emptyList<Int>(), AmountTextScanner.violations(styled))
    }
}
