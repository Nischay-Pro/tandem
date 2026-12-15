package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.feature.transactions.receipt.ReceiptScanner

/** A receipt being read into the new transaction: its progress, preview, menu and result message. */
internal class TransactionReceiptScanState {
    var scanningReceipt by mutableStateOf(false)
    var receiptPreview by mutableStateOf<ImageBitmap?>(null)
    var showReceiptMenu by mutableStateOf(false)
    var receiptMessage by mutableStateOf<Pair<String, InlineMessageKind>?>(null)

    /** The text read from the last receipt, for splitting the transaction by its items. */
    var receiptLines by mutableStateOf<List<String>?>(null)
    lateinit var receiptScanner: ReceiptScanner
    private var cancelled = false

    fun start() {
        if (receiptScanner.canTakePhoto) showReceiptMenu = true else receiptScanner.choosePhoto()
    }

    /** A scan asked for from outside the form, such as the menu: the camera opens straight away, or the library without one. */
    fun openScanner() {
        if (receiptScanner.canTakePhoto) receiptScanner.takePhoto() else receiptScanner.choosePhoto()
    }

    fun started(preview: ImageBitmap?) {
        if (preview != null && cancelled) return
        if (preview == null) {
            cancelled = false
            receiptLines = null
        }
        scanningReceipt = true
        if (preview != null) receiptPreview = preview
        receiptMessage = null
    }

    fun cancel() {
        cancelled = true
        scanningReceipt = false
    }

    /** Whether a result that arrives now still belongs to a scan the person is waiting for. */
    fun wantsResult() = !cancelled
}
