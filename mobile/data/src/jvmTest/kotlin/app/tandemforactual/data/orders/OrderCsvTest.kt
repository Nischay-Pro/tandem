package app.tandemforactual.data.orders

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OrderCsvTest {
    @Test
    fun readsQuotedCellsLineEndingsAndOtherDelimiters() {
        assertEquals(
            listOf(listOf("Name", "Price"), listOf("Mug, large", "say \"hi\""), listOf("Tea", "")),
            readOrderCsv("\uFEFF" + listOf("Name,Price", """"Mug, large",  "say ""hi"""""", "", "Tea,").joinToString("\r\n")),
        )
        assertEquals(listOf(listOf("a", "b"), listOf("1,5", "2")), readOrderCsv("a;b\n1,5;2\n"))
        assertEquals(listOf(listOf("a", "b"), listOf("1", "2")), readOrderCsv(listOf("a\tb", "1\t2").joinToString("\n")))
        assertEquals(listOf(listOf("a", "b\nc")), readOrderCsv("a,\"b\nc"))
        assertEquals(listOf(listOf("5\" pan", "x")), readOrderCsv("5\" pan,x"))
        assertEquals(emptyList(), readOrderCsv(""))
    }

    @Test
    fun headersReadTheSameWhateverTheirSpelling() {
        assertEquals("orderid", orderHeaderKey("Order ID"))
        assertEquals("orderid", orderHeaderKey("order_id"))
        assertEquals("carriernametrackingnumber", orderHeaderKey("Carrier Name & Tracking Number"))
    }

    @Test
    fun readsAmountsInHundredths() {
        assertEquals(1_234L, parseOrderAmount("12.34"))
        assertEquals(123_456L, parseOrderAmount("$1,234.56"))
        assertEquals(123_456L, parseOrderAmount("1.234,56 €"))
        assertEquals(-500L, parseOrderAmount("'-5.00'"))
        assertEquals(-500L, parseOrderAmount("(5.00)"))
        assertEquals(1_200L, parseOrderAmount("12"))
        assertEquals(1_250L, parseOrderAmount("12.5"))
        assertEquals(123_400L, parseOrderAmount("1,234"))
        assertEquals(50L, parseOrderAmount(".5"))
        assertNull(parseOrderAmount("Not Available"))
        assertNull(parseOrderAmount(""))
        assertNull(parseOrderAmount("12345678901234"))
    }

    @Test
    fun readsDatesInTheCommonFormats() {
        assertEquals("2024-01-15", parseOrderDate("2024-01-15T20:12:34.000Z", dayFirst = false))
        assertEquals("2024-01-05", parseOrderDate("'2024/1/5'", dayFirst = false))
        assertEquals("2024-05-01", parseOrderDate("05/01/2024", dayFirst = false))
        assertEquals("2024-01-05", parseOrderDate("05/01/2024", dayFirst = true))
        assertEquals("2024-12-25", parseOrderDate("25/12/2024", dayFirst = false))
        assertEquals("2024-05-25", parseOrderDate("05/25/2024", dayFirst = true))
        assertEquals("2024-05-01", parseOrderDate("01.05.2024", dayFirst = false))
        assertEquals("2024-12-25", parseOrderDate("12/25/24 10:00", dayFirst = false))
        assertEquals("2024-05-01", parseOrderDate("May 1, 2024", dayFirst = false))
        assertEquals("2024-05-01", parseOrderDate("Wed, May 1st, 2024", dayFirst = false))
        assertEquals("2024-05-01", parseOrderDate("1 May 2024", dayFirst = false))
        assertEquals("2024-02-29", parseOrderDate("2024-02-29", dayFirst = false))
        assertEquals("2000-02-29", parseOrderDate("2000-02-29", dayFirst = false))
        assertNull(parseOrderDate("2023-02-29", dayFirst = false))
        assertNull(parseOrderDate("2023-04-31", dayFirst = false))
        assertNull(parseOrderDate("13/13/2024", dayFirst = false))
        assertNull(parseOrderDate("1 Foo 2024", dayFirst = false))
        assertNull(parseOrderDate("Foo 1, 2024", dayFirst = false))
        assertNull(parseOrderDate("1980-01-01", dayFirst = false))
        assertNull(parseOrderDate("Not Available", dayFirst = false))
    }
}
