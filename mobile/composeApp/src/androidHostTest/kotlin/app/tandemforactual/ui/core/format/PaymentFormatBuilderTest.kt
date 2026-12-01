package app.tandemforactual.ui.core.format

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PaymentFormatBuilderTest {
    private fun read(
        pattern: String,
        message: String,
    ) = readPaymentText(message, listOf(PaymentTextFormat("", Regex(pattern, RegexOption.IGNORE_CASE), emptyList())))

    private fun mark(
        sample: String,
        marks: List<MarkedPart>,
        part: PaymentPart,
        text: String,
    ): List<MarkedPart> {
        val words = messageWords(sample)
        return text.split(' ').fold(marks) { current, word ->
            markWord(current, words, part, words.first { sample.substring(it.start, it.end) == word })
        }
    }

    @Test
    fun aMarkedBankTextReadsTheNextMessageFromTheSameBank() {
        val sample = "Rs 1,250.00 debited from A/c XX4521 to SWIGGY on 30-11-26. Ref 88123. Avl bal Rs 5,000.00"
        var marks = suggestedParts(sample)
        assertEquals(listOf("1,250.00", "30-11-26"), marks.map { sample.substring(it.start, it.end) })
        marks = mark(sample, marks, PaymentPart.ACCOUNT, "XX4521")
        marks = mark(sample, marks, PaymentPart.PAYEE, "SWIGGY")
        marks = mark(sample, marks, PaymentPart.REFERENCE, "88123")
        val pattern = paymentPattern(sample, marks)
        assertNull(paymentFormatProblem(pattern, sample), pattern)

        val next = read(pattern, "Rs 99.50 debited from A/c XX4521 to Uber India on 01-12-26. Ref 99. Avl bal Rs 4,900.50")!!
        assertEquals(9_950, next.amountMinor)
        assertFalse(next.isIncome)
        assertEquals("Uber India", next.payee)
        assertEquals("XX4521", next.accountDigits)
        assertEquals("01-12-26", next.dateText)
        assertEquals("99", next.reference)

        assertEquals(marks.sortedBy { it.start }, markedParts(pattern, sample))
    }

    @Test
    fun aPayeeAtTheEndTakesTheRestOfTheLineAndTheDirectionWordSetsIncome() {
        val sample = "You received \$12.00 from Corner Shop"
        var marks = suggestedParts(sample)
        marks = mark(sample, marks, PaymentPart.DIRECTION, "received")
        marks = mark(sample, marks, PaymentPart.PAYEE, "Corner Shop")
        val pattern = paymentPattern(sample, marks)
        assertTrue(pattern.endsWith("""(?<payee>[^\n]+)"""), pattern)
        val next = read(pattern, "You received \$3.10 from Blue Bottle Coffee")!!
        assertEquals(310, next.amountMinor)
        assertTrue(next.isIncome)
        assertEquals("Blue Bottle Coffee", next.payee)
    }

    @Test
    fun aMarkedWordKeepsItsSymbolsAndSeveralWordsStretch() {
        val sample = "Alert: \$42.85 debited from Checking-4821 at Trader Joe's on 2026-11-27. Ref: TXN/994182"
        var marks = suggestedParts(sample)
        marks = mark(sample, marks, PaymentPart.DIRECTION, "debited")
        marks = mark(sample, marks, PaymentPart.ACCOUNT, "Checking-4821")
        marks = mark(sample, marks, PaymentPart.PAYEE, "Trader Joe's")
        marks = mark(sample, marks, PaymentPart.DATE, "2026-11-27")
        marks = mark(sample, marks, PaymentPart.REFERENCE, "TXN/994182")
        val pattern = paymentPattern(sample, marks)
        assertNull(paymentFormatProblem(pattern, sample), pattern)
        val next = read(pattern, "Alert: \$7.00 debited from Savings-0001 at Café Rouge on 2026-12-02. Ref: AB/1")!!
        assertEquals(700, next.amountMinor)
        assertEquals("Savings-0001", next.accountDigits)
        assertEquals("Café Rouge", next.payee)
        assertEquals("2026-12-02", next.dateText)
        assertEquals("AB/1", next.reference)
        assertEquals("""[\wÉ]+""", PaymentPart.ACCOUNT.shape("Épargne", last = false))
    }

    @Test
    fun suggestsAPlainDecimalAndAWrittenDate() {
        val sample = "Card spent 12.40 at Cafe on 5 Nov 2026"
        assertEquals(listOf("12.40", "5 Nov 2026"), suggestedParts(sample).map { sample.substring(it.start, it.end) })
        assertEquals(emptyList(), suggestedParts("Nothing here"))
    }

    @Test
    fun tappingWordsExtendsMovesAndClearsAMark() {
        val sample = "Paid (Corner Shop Ltd), thanks"
        val words = messageWords(sample)
        assertEquals(listOf("Paid", "Corner", "Shop", "Ltd", "thanks"), words.map { sample.substring(it.start, it.end) })
        val corner = mark(sample, emptyList(), PaymentPart.PAYEE, "Corner")
        val extended = markWord(corner, words, PaymentPart.PAYEE, words[2])
        assertEquals("Corner Shop", extended.single().let { sample.substring(it.start, it.end) })
        val backwards = markWord(mark(sample, emptyList(), PaymentPart.PAYEE, "Shop"), words, PaymentPart.PAYEE, words[1])
        assertEquals("Corner Shop", backwards.single().let { sample.substring(it.start, it.end) })
        assertEquals(emptyList(), markWord(extended, words, PaymentPart.PAYEE, words[1]))
        assertEquals("thanks", markWord(extended, words, PaymentPart.PAYEE, words[4]).single().let { sample.substring(it.start, it.end) })
        val replaced = markWord(extended, words, PaymentPart.REFERENCE, words[2])
        assertEquals(listOf(PaymentPart.REFERENCE), replaced.map { it.part })
    }

    @Test
    fun aHandWrittenPatternThatMissesItsSampleMarksNothing() {
        assertEquals(emptyList(), markedParts("""spent (?<amount>\d+)""", "nothing"))
        assertEquals(emptyList(), markedParts("(", "x"))
    }
}
