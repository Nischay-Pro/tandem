package app.tandemforactual.ui.core.automation

import app.tandemforactual.ui.core.MILLIS_PER_DAY
import app.tandemforactual.ui.core.MILLIS_PER_MINUTE
import app.tandemforactual.ui.core.format.BUILT_IN_PAYMENT_FORMATS
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotificationCaptureTest {
    @Test
    fun onlyPickedAppsAreReadAndOnlyWhileCaptureIsOn() {
        val picked = mapOf(NotificationCapture.APPS to " com.bank.app ,com.wallet.app,,")
        assertEquals(setOf("com.bank.app", "com.wallet.app"), NotificationCapture.decodeApps(picked[NotificationCapture.APPS]))
        assertFalse(NotificationCapture.allows(picked, "com.bank.app"))

        val on = picked + (NotificationCapture.ENABLED to "true")
        assertTrue(NotificationCapture.allows(on, "com.bank.app"))
        assertTrue(NotificationCapture.allows(on, "com.wallet.app"))
        assertFalse(NotificationCapture.allows(on, "com.chat.app"))
        assertFalse(NotificationCapture.allows(on, ""))
        assertFalse(NotificationCapture.allows(mapOf(NotificationCapture.ENABLED to "true"), "com.bank.app"))
        assertEquals(emptySet(), NotificationCapture.decodeApps(null))
        assertEquals("com.a,com.b", NotificationCapture.encodeApps(setOf("com.b", "com.a")))
    }

    @Test
    fun aBankNotificationIsReadWithTheSharedTextFormats() {
        val payment = assertNotNull(notificationPayment("HDFC Bank\n$UPI_SENT", BUILT_IN_PAYMENT_FORMATS))
        assertEquals(25_000L, payment.amountMinor)
        assertFalse(payment.isIncome)
        assertEquals("SWIGGY", payment.payeeHint)
        assertEquals("1234", payment.accountDigits)
        assertEquals("433212345678", payment.reference)

        val input = notificationPaymentInput(payment, listOf("savings" to "Savings 9999", "hdfc" to "HDFC 1234"))
        assertEquals(
            AutomationTransactionInput(
                amount = "-250.00",
                payee = "SWIGGY",
                account = "hdfc",
                externalId = "notification:433212345678",
                amountFormat = AutomationAmountFormat.PLAIN,
            ),
            input,
        )
    }

    @Test
    fun paymentWordingIsNeededWhenNoFormatReadsTheNotification() {
        assertNull(notificationPayment("Get ₹500 cashback on your next order today", BUILT_IN_PAYMENT_FORMATS))
        assertNull(notificationPayment("Your statement is ready", BUILT_IN_PAYMENT_FORMATS))
        assertNull(notificationPayment("", BUILT_IN_PAYMENT_FORMATS))

        val wallet = assertNotNull(notificationPayment("Blue Bottle Coffee\n\$4.50 with Visa •• 1234", BUILT_IN_PAYMENT_FORMATS))
        assertEquals(450L, wallet.amountMinor)
        assertFalse(wallet.isIncome)

        val salary = assertNotNull(notificationPayment("₹1,200.05 credited to your account", BUILT_IN_PAYMENT_FORMATS))
        assertTrue(salary.isIncome)
        val input = notificationPaymentInput(salary, emptyList())
        assertEquals("+1200.05", input.amount)
        assertNull(input.account)
        assertNull(input.externalId)
    }

    @Test
    fun onePaymentIsKeyedByItsReferenceAndByItsAmountAndDirection() {
        val bank = assertNotNull(notificationPayment(UPI_SENT, BUILT_IN_PAYMENT_FORMATS))
        assertEquals(listOf("ref:433212345678", "pay:25000:out"), paymentKeys(bank))
        val app = assertNotNull(notificationPayment("Paid ₹250 to Swiggy using UPI", BUILT_IN_PAYMENT_FORMATS))
        assertEquals(listOf("pay:25000:out"), paymentKeys(app))

        val seen = CapturedKeys(emptyMap()).plus(paymentKeys(bank), NOW)
        assertTrue(seen.repeats(paymentKeys(app), NOW + 60_000))
        assertTrue(seen.repeats(paymentKeys(bank), NOW + 60_000))
    }

    @Test
    fun amountsAreForgottenAfterAFewMinutesAndReferencesAfterDays() {
        val keys = listOf("ref:A1", "pay:1000:out")
        val seen = CapturedKeys.decode(CapturedKeys(emptyMap()).plus(keys, NOW).encode())
        assertEquals(mapOf("ref:A1" to NOW, "pay:1000:out" to NOW), seen.seen)

        val later = NOW + 16 * MINUTE
        assertFalse(seen.repeats(listOf("pay:1000:out"), later))
        assertTrue(seen.repeats(listOf("ref:A1"), later))
        assertFalse(seen.repeats(listOf("ref:A1"), NOW + 4 * DAY))
        assertFalse(seen.repeats(listOf("pay:2000:out", "pay:1000:in"), NOW))

        val pruned = seen.plus(listOf("pay:2000:out"), later)
        assertEquals(setOf("ref:A1", "pay:2000:out"), pruned.seen.keys)
        assertEquals(emptyMap(), CapturedKeys.decode("not json").seen)
        assertEquals(emptyMap(), CapturedKeys.decode(null).seen)
    }

    @Test
    fun onlyTheNewestKeysAreKept() {
        var seen = CapturedKeys(emptyMap())
        repeat(250) { seen = seen.plus(listOf("ref:$it"), NOW + it) }
        assertEquals(200, seen.seen.size)
        assertTrue(seen.repeats(listOf("ref:249"), NOW + 300))
        assertFalse(seen.repeats(listOf("ref:0"), NOW + 300))
    }

    private companion object {
        const val UPI_SENT = "Sent Rs.250.00 From HDFC Bank A/C *1234 To SWIGGY On 28/11/26 Ref 433212345678 Not You? Call 18002586161"
        const val NOW = 1_795_000_000_000L
        const val MINUTE = MILLIS_PER_MINUTE
        const val DAY = MILLIS_PER_DAY
    }
}
