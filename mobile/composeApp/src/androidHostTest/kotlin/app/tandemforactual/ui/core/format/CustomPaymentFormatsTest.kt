package app.tandemforactual.ui.core.format

import app.tandemforactual.data.planning.CustomPaymentFormat
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.payment_problem_empty
import app.tandemforactual.ui.generated.resources.payment_problem_invalid
import app.tandemforactual.ui.generated.resources.payment_problem_nested_repeat
import app.tandemforactual.ui.generated.resources.payment_problem_no_amount
import app.tandemforactual.ui.generated.resources.payment_problem_no_match
import app.tandemforactual.ui.generated.resources.payment_problem_too_long
import app.tandemforactual.ui.generated.resources.payment_read_in
import app.tandemforactual.ui.generated.resources.payment_read_out
import app.tandemforactual.ui.generated.resources.payment_read_payee
import app.tandemforactual.ui.generated.resources.payment_read_reference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CustomPaymentFormatsTest {
    private val good = """spent (?<amount>[\d.]+) at (?<payee>\w+)"""

    @Test
    fun aPatternMustCompileNameTheAmountAndReadItsSample() {
        assertNull(paymentFormatProblem(good, "You spent 12.40 at Cafe"))
        assertEquals(uiText(Res.string.payment_problem_empty), paymentFormatProblem(" ", "x"))
        assertEquals(uiText(Res.string.payment_problem_no_amount), paymentFormatProblem("spent ([\\d.]+)", "spent 4"))
        assertEquals(uiText(Res.string.payment_problem_invalid), paymentFormatProblem("(?<amount>[\\d", "spent 4"))
        assertEquals(uiText(Res.string.payment_problem_no_match), paymentFormatProblem(good, "Nothing to see"))
        assertEquals(uiText(Res.string.payment_problem_too_long, 500), paymentFormatProblem("(?<amount>\\d)" + "x".repeat(600), "1"))
    }

    @Test
    fun aRepeatInsideARepeatIsRefused() {
        val nestedMessage = uiText(Res.string.payment_problem_nested_repeat)
        listOf(
            "(?<amount>(\\d+)+)",
            "(?<amount>((a)+)+)",
            "(?<amount>(?:(\\d)+)+)",
            "(?<amount>(\\d+(?:,\\d+)*)+)",
            "(?<amount>(?:\\d{1,2})+)",
            "(?<amount>(\\d+){2,})",
            "(?<amount>(\\d+){1,3})",
            "(?<amount>(\\d+){5})",
        ).forEach { pattern ->
            assertEquals(nestedMessage, paymentFormatProblem(pattern, "12"), pattern)
        }
        assertNull(paymentFormatProblem("(?<amount>\\d+)(?: on (?<date>\\S+))?", "12 on 1/2"))
        assertNull(paymentFormatProblem("""(?<amount>\d+)(?: on (?<date>(?:\d{1,2}/){2}\d{2,4}))?""", "12 on 11/28/2026"))
        assertNull(paymentFormatProblem("spent (?<amount>\\d+)(?:\\+)+", "spent 12++"))
        assertNull(paymentFormatProblem("spent (?<amount>\\d+)(?:[+]+)", "spent 12++"))
    }

    @Test
    fun onlyUsableFormatsAreTriedAndTheirReadingIsDescribed() {
        val saved = listOf(CustomPaymentFormat("a", "Mine", good, "You spent 12.40 at Cafe"), CustomPaymentFormat("b", "Broken", "(", "x"))
        val formats = customPaymentFormats(saved)
        assertEquals(listOf("Mine"), formats.map { it.name })
        val read = assertNotNull(readPaymentText("I spent 3.00 at Deli", formats))
        assertEquals(
            listOf(uiText(Res.string.payment_read_out, "$3.00"), uiText(Res.string.payment_read_payee, "Deli")),
            describeReadPayment(read) { "$" + it / 100 + "." + (it % 100).toString().padStart(2, '0') },
        )
        assertEquals(
            listOf(uiText(Res.string.payment_read_in, "1"), uiText(Res.string.payment_read_reference, "9")),
            describeReadPayment(ReadPayment(1, true, null, null, null, "9")) { it.toString() },
        )
    }
}
