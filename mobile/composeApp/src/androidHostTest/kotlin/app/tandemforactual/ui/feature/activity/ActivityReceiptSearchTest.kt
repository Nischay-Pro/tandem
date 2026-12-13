package app.tandemforactual.ui.feature.activity

import app.tandemforactual.data.planning.ReceiptPhotoSettings
import app.tandemforactual.data.planning.ReceiptPhotoUsage
import app.tandemforactual.ui.core.BYTES_PER_MEGABYTE
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.search.ActivitySearchRecord
import app.tandemforactual.ui.core.search.matchesActivitySearch
import app.tandemforactual.ui.core.search.withReceipts
import app.tandemforactual.ui.feature.sync.receiptPhotosAlmostFull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class ActivityReceiptSearchTest {
    private fun record(id: String?) =
        ActivitySearchRecord("Shop", null, "Checking", null, "Food", null, "", "2026-12-01", -500, recordId = id)

    @Test
    fun findsTransactionsWithAndWithoutAReceiptPhoto() {
        val plain = record("t2")
        val records = listOf(record("t1"), plain, record(null)).withReceipts(setOf("t1"))
        val has = ActivitySearchFilter(ActivitySearchField.HAS_RECEIPT, "", "Has receipt".asUiText())
        val without = ActivitySearchFilter(ActivitySearchField.NO_RECEIPT, "", "No receipt".asUiText())

        assertEquals(listOf("t1"), records.filter { matchesActivitySearch(it, "", listOf(has)) }.map { it.recordId })
        assertEquals(listOf("t2", null), records.filter { matchesActivitySearch(it, "", listOf(without)) }.map { it.recordId })
        assertSame(plain, records[1])
        assertEquals(listOf(false, false, false), records.withReceipts(emptySet()).map { it.hasReceipt })
    }

    @Test
    fun warnsOnceReceiptPhotosFillNineTenthsOfTheLimit() {
        val megabyte = BYTES_PER_MEGABYTE
        val settings = ReceiptPhotoSettings(limitMegabytes = 100)
        assertNull(receiptPhotosAlmostFull(settings, ReceiptPhotoUsage(10, 89 * megabyte)))
        assertEquals(100 * megabyte, receiptPhotosAlmostFull(settings, ReceiptPhotoUsage(10, 90 * megabyte)))
        assertNull(receiptPhotosAlmostFull(settings.copy(limitMegabytes = 0), ReceiptPhotoUsage(10, 900 * megabyte)))
    }
}
