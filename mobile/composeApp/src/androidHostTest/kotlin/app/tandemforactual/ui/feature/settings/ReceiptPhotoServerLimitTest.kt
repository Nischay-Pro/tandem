package app.tandemforactual.ui.feature.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReceiptPhotoServerLimitTest {
    private val defaultServer = 2_147_483_648L

    @Test
    fun theDefaultServerHoldsEveryLimitButNoLimit() {
        RECEIPT_PHOTO_LIMITS_MB.filter { it > 0 }.forEach { assertFalse(receiptPhotosOutgrowServer(it, defaultServer)) }
        assertTrue(receiptPhotosOutgrowServer(0, defaultServer))
        assertEquals(1_207_959_552L, receiptPhotoServerRoom(defaultServer))
    }

    @Test
    fun warnsOnlyWhenTheChosenLimitOutgrowsASmallerServer() {
        val small = 100L * 1_048_576
        assertEquals(58_982_400L, receiptPhotoServerRoom(small))
        assertTrue(receiptPhotosOutgrowServer(100, small))
        assertFalse(receiptPhotosOutgrowServer(56, small))
        assertTrue(receiptPhotosOutgrowServer(57, small))
        assertFalse(receiptPhotosOutgrowServer(1_024, Long.MAX_VALUE))
    }

    @Test
    fun staysQuietWhileTheServerLimitIsUnknown() {
        assertFalse(receiptPhotosOutgrowServer(0, null))
        assertFalse(receiptPhotosOutgrowServer(1_024, null))
    }
}
