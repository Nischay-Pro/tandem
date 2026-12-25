package app.tandemforactual.data.store

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** Asking for the same order again is told apart from asking for another one. */
class ActivityScanOrderTest {
    private val payees = mapOf("payee-market" to "Corner Market", "payee-cafe" to "Café du Monde")

    @Test
    fun twoPayeeOrdersWithTheSameNamesAreEqualAndHashTheSame() {
        val first = payeeScanOrder(payees, "No payee", "Deleted payee")
        val second = payeeScanOrder(payees.toMap(), "No payee", "Deleted payee")

        assertEquals(first, second)
        assertEquals(first.hashCode(), second.hashCode())
    }

    @Test
    fun aFlippedOrAnotherKindOfOrderIsNotTheSame() {
        val newestFirst = ActivityScanOrder(key = "amount", older = true)
        val oldestFirst = ActivityScanOrder(key = "amount", older = false)
        val more = payeeScanOrder(payees + ("payee-bakery" to "Sunrise Bakery"), "No payee", "Deleted payee")

        assertNotEquals(newestFirst, oldestFirst)
        assertNotEquals(newestFirst, ActivityScanOrder(key = "payee"))
        assertNotEquals(payeeScanOrder(payees, "No payee", "Deleted payee"), more)
        assertNotEquals<Any?>(newestFirst, "amount")
        assertEquals(null, newestFirst.group(0))
    }
}
