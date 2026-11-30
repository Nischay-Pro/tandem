package app.tandemforactual.ui.core.format

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking

class OnDeviceTextTest {
    private class Model(
        private val reading: OnDeviceReading?,
    ) : OnDeviceTransactionReader {
        var asked = 0

        override fun read(
            text: String,
            completion: (OnDeviceReading?) -> Unit,
        ) {
            asked++
            completion(reading)
        }
    }

    private val message = "Thanks for shopping at Blue Bottle Coffee. Your total today was 12.40 on the card ending 1234."

    @Test
    fun theModelReadsMessagesNoFormatKnows() =
        runBlocking {
            val model = Model(OnDeviceReading("12.40", isIncome = false, payee = " Blue Bottle Coffee ", date = "2026-11-29"))
            val read = readSharedTransactionText(message, emptyList(), model)
            assertEquals(1, model.asked)
            assertEquals(1_240L, read?.amountMinor)
            assertEquals("Blue Bottle Coffee", read?.payeeHint)
            assertEquals("2026-11-29", read?.dateText)
        }

    @Test
    fun aKnownFormatIsReadWithoutTheModel() =
        runBlocking {
            val model = Model(OnDeviceReading("99.00", isIncome = true, payee = "Wrong", date = null))
            val sms =
                "Dear UPI user A/C X1234 debited by 120.0 on date 28Nov26 trf to ZOMATO Refno 433298765432. If not u? call 1800111109. -SBI"
            val read = readSharedTransactionText(sms, BUILT_IN_PAYMENT_FORMATS, model)
            assertEquals(0, model.asked)
            assertEquals(parseSharedTransactionText(sms, BUILT_IN_PAYMENT_FORMATS), read)
        }

    @Test
    fun anAmountTheMessageDoesNotContainFallsBackToTheRules() =
        runBlocking {
            val invented = readSharedTransactionText(message, emptyList(), Model(OnDeviceReading("45.00", false, "Blue Bottle", null)))
            assertEquals(parseSharedTransactionText(message, emptyList()), invented)
            val nothing = readSharedTransactionText(message, emptyList(), Model(null))
            assertEquals(parseSharedTransactionText(message, emptyList()), nothing)
            assertEquals(parseSharedTransactionText(message, emptyList()), readSharedTransactionText(message, emptyList(), null))
            assertNull(readSharedTransactionText("   ", emptyList(), Model(null)))
        }

    @Test
    fun onlyAReadingWithAnAmountIsTrusted() {
        assertNull(trustedReading(OnDeviceReading(null, false, "Shop", null), message))
        assertNull(trustedReading(OnDeviceReading(" ", false, "Shop", null), message))
        assertNull(trustedReading(OnDeviceReading("$", false, "Shop", null), message))
        assertNull(trustedReading(OnDeviceReading("12.40", false, "123", null), message)?.payeeHint)
    }
}
