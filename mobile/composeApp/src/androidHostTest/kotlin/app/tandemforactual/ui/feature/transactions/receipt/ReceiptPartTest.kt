package app.tandemforactual.ui.feature.transactions.receipt

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReceiptPartTest {
    private val lines = listOf("Milk 2.49", "Bread 3.10", "Eggs 4.20", "Total 9.79")

    @Test
    fun aReceiptWithOnlyATotalLeavesPayeeAndDateAndSaysSo() =
        runBlocking {
            val receipt = parseReceiptText(lines, "2026-12-25")
            assertNull(receipt.date)

            val (found, missing) = receiptPartsRead(receipt, payeeFilled = false)

            assertEquals(listOf(ReceiptPart.TOTAL), found)
            assertEquals(listOf(ReceiptPart.PAYEE, ReceiptPart.DATE), missing)
            assertEquals("Found: total. Not recognised: payee, date.", receiptReadSummary(found, missing))
        }

    @Test
    fun aMerchantThatMatchesNoPayeeCountsAsNotRecognised() =
        runBlocking {
            val receipt = parseReceiptText(listOf("Corner Market", "Total 9.79", "25/12/2026"), "2026-12-25")

            val (found, missing) = receiptPartsRead(receipt, payeeFilled = false)

            assertEquals(listOf(ReceiptPart.TOTAL, ReceiptPart.DATE), found)
            assertEquals("Found: total, date. Not recognised: payee.", receiptReadSummary(found, missing))
        }

    @Test
    fun aFullyReadReceiptHasNothingToReport() =
        runBlocking {
            val receipt = parseReceiptText(listOf("Corner Market", "Total 9.79", "25/12/2026"), "2026-12-25")

            val (found, missing) = receiptPartsRead(receipt, payeeFilled = true)

            assertNull(receiptReadSummary(found, missing))
        }
}
