package app.tandemforactual.ui.feature.transactions.components

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.feature.transactions.receipt.ReceiptScanner
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TransactionReceiptScanStateTest {
    private val photo = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).asImageBitmap()

    @Test
    fun startingAScanShowsItsPreviewAndClearsTheLastMessage() {
        val scan = TransactionReceiptScanState()
        scan.receiptMessage = "Couldn’t read this receipt." to InlineMessageKind.ERROR

        scan.started(null)
        scan.started(photo)

        assertTrue(scan.scanningReceipt)
        assertSame(photo, scan.receiptPreview)
        assertNull(scan.receiptMessage)
        assertTrue(scan.wantsResult())
    }

    @Test
    fun cancellingReturnsToTheFormAndIgnoresTheRestOfThatScan() {
        val scan = TransactionReceiptScanState()
        scan.started(null)

        scan.cancel()
        scan.started(photo)

        assertFalse(scan.scanningReceipt)
        assertNull(scan.receiptPreview)
        assertFalse(scan.wantsResult())
    }

    @Test
    fun aNewScanAfterCancellingIsReadAgain() {
        val scan = TransactionReceiptScanState()
        scan.started(null)
        scan.cancel()

        scan.started(null)

        assertTrue(scan.scanningReceipt)
        assertTrue(scan.wantsResult())
    }

    @Test
    fun aScanAskedForFromTheMenuOpensTheCameraWithoutTheChoiceMenu() {
        val opened = mutableListOf<String>()
        val scan = TransactionReceiptScanState()
        scan.receiptScanner = ReceiptScanner(true, { opened += "camera" }, { opened += "library" })

        scan.openScanner()

        assertEquals(listOf("camera"), opened)
        assertFalse(scan.showReceiptMenu)
    }

    @Test
    fun aScanAskedForWithoutACameraOpensTheLibrary() {
        val opened = mutableListOf<String>()
        val scan = TransactionReceiptScanState()
        scan.receiptScanner = ReceiptScanner(false, { opened += "camera" }, { opened += "library" })

        scan.openScanner()

        assertEquals(listOf("library"), opened)
    }
}
