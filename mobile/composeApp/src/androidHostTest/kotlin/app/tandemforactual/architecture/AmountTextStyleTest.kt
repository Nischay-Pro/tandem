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
    fun moneyTextIsNeverShortened() {
        val violations =
            Konsist
                .scopeFromProduction("composeApp")
                .files
                .filter { "/src/commonMain/" in it.path }
                .flatMap { file -> AmountTextScanner.shortenedViolations(file.text).map { "${file.path.substringAfter("/kotlin/")}:$it" } }
        if (violations.isNotEmpty()) {
            fail("Money drawn with an ellipsis or a clip; let it wrap or stack instead:\n" + violations.sorted().joinToString("\n"))
        }
    }

    @Test
    fun scannerFlagsShortenedMoneyOnly() {
        val shortened =
            """
            fun Row(state: AppState) {
                Text(state.maskedCurrency(5), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(amountAnnotatedString(start, digits), overflow = TextOverflow.Clip)
            }
            """.trimIndent()
        val kept =
            """
            fun Row(state: AppState) {
                Text(state.maskedCurrency(5), style = tabularTextStyle)
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            """.trimIndent()
        assertEquals(listOf(2, 3), AmountTextScanner.shortenedViolations(shortened))
        assertEquals(emptyList<Int>(), AmountTextScanner.shortenedViolations(kept))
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

    @Test
    fun scannerFlagsAmountsInRowsTilesAndPillsWithoutTheirFlag() {
        val unflagged =
            """
            fun Rows(state: AppState) {
                ListRow(leading = RowLeading.None, title = money(payment.amountMinor))
                ListRow(account.name, account.balanceMinor?.let { state.maskedAccountMoney(it, code) }, leading = RowLeading.None)
                ChoiceRow(title, state.maskedAccountMoney(amount, currency), selected = true) {}
                FilterPills(STEPS.map { it to state.formatCurrency(it) }, selected, onSelect)
                StatTile(label, state.maskedCurrency(income), detail)
            }
            """.trimIndent()
        val flagged =
            """
            fun Rows(state: AppState) {
                ListRow(leading = RowLeading.None, title = money(payment.amountMinor), options = ListRowOptions(titleIsAmount = true))
                ListRow(name, stringResource(Res.string.share, state.maskedCurrency(share)), leading = RowLeading.None)
                ChoiceRow(title, state.maskedAccountMoney(amount, currency), selected = true, subtitleIsAmount = true) {}
                FilterPills(STEPS.map { it to state.formatCurrency(it) }, selected, onSelect, amountLabels = true)
                StatTile(label, state.maskedCurrency(income), detail, amount = true)
                StatTile(label, months, detail)
            }
            """.trimIndent()
        assertEquals(listOf(2, 3, 4, 5, 6), AmountTextScanner.violations(unflagged))
        assertEquals(emptyList<Int>(), AmountTextScanner.violations(flagged))
    }
}
