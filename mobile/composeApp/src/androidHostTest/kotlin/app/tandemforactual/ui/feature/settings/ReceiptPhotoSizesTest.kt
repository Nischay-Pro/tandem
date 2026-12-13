package app.tandemforactual.ui.feature.settings

import app.tandemforactual.data.planning.ReceiptPhotoQuality
import app.tandemforactual.data.planning.ReceiptPhotoUsage
import app.tandemforactual.ui.core.BYTES_PER_KILOBYTE
import app.tandemforactual.ui.core.session.planning.fitReceiptPhoto
import app.tandemforactual.ui.core.session.planning.receiptPhotoMaxBytes
import app.tandemforactual.ui.core.session.planning.receiptPhotoTargetBytes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReceiptPhotoSizesTest {
    @Test
    fun eachSizeStepsDownUntilAPhotoFitsItsTarget() {
        val tried = mutableListOf<Pair<Int, Int>>()
        val target = receiptPhotoTargetBytes(ReceiptPhotoQuality.STANDARD)
        val fits =
            fitReceiptPhoto(ReceiptPhotoQuality.STANDARD) { edge, quality ->
                tried += edge to quality
                ByteArray(if (edge > 1_024) target + 1 else target)
            }
        assertEquals(listOf(1_200 to 55, 1_024 to 50), tried)
        assertEquals(target, fits?.size)
        assertEquals(60 * BYTES_PER_KILOBYTE, receiptPhotoTargetBytes(ReceiptPhotoQuality.SMALL))
        assertEquals(250 * BYTES_PER_KILOBYTE, receiptPhotoTargetBytes(ReceiptPhotoQuality.HIGH))
        assertEquals(listOf(120, 200, 400), ReceiptPhotoQuality.entries.map { receiptPhotoMaxBytes(it) / BYTES_PER_KILOBYTE })
    }

    @Test
    fun keepsTheSmallestAttemptOnlyWhileItFitsTheLimit() {
        val max = receiptPhotoMaxBytes(ReceiptPhotoQuality.SMALL)
        assertEquals(max - 2, fitReceiptPhoto(ReceiptPhotoQuality.SMALL) { edge, _ -> ByteArray(max - edge / 400) }?.size)
        assertNull(fitReceiptPhoto(ReceiptPhotoQuality.SMALL) { _, _ -> ByteArray(max + 1) })
        assertNull(fitReceiptPhoto(ReceiptPhotoQuality.HIGH) { _, _ -> null })
        assertEquals(max, fitReceiptPhoto(ReceiptPhotoQuality.SMALL) { edge, _ -> if (edge == 1_000) ByteArray(max) else null }?.size)
    }

    @Test
    fun estimatesFromTheAverageOrTheChosenSize() {
        assertEquals(100L * 100 * BYTES_PER_KILOBYTE, receiptPhotoEstimate(ReceiptPhotoUsage(0, 0), ReceiptPhotoQuality.STANDARD))
        assertEquals(100L * 50_000, receiptPhotoEstimate(ReceiptPhotoUsage(2, 100_000), ReceiptPhotoQuality.HIGH))
    }
}
