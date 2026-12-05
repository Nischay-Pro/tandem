@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import app.tandemforactual.data.planning.ReceiptPhotoSettings
import app.tandemforactual.ui.app.HeaderMenuAction
import app.tandemforactual.ui.app.TandemHeaderMenu
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.receiptPhotoSettings
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.FeedbackMessageOwner
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.transactions.receipt.ReceiptPhotoViewer
import app.tandemforactual.ui.feature.transactions.receipt.ReceiptScanner
import app.tandemforactual.ui.feature.transactions.receipt.fillFromOrder
import app.tandemforactual.ui.feature.transactions.receipt.fillNewTransaction
import app.tandemforactual.ui.feature.transactions.receipt.parseReceiptText
import app.tandemforactual.ui.feature.transactions.receipt.parseSharedOrder
import app.tandemforactual.ui.feature.transactions.receipt.rememberReceiptPhotoImage
import app.tandemforactual.ui.feature.transactions.receipt.rememberReceiptScanner
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.account_icon_choose_photo
import app.tandemforactual.ui.generated.resources.transactions_order_filled_in
import app.tandemforactual.ui.generated.resources.transactions_order_other_currency
import app.tandemforactual.ui.generated.resources.transactions_reading_receipt
import app.tandemforactual.ui.generated.resources.transactions_receipt_filled_in
import app.tandemforactual.ui.generated.resources.transactions_receipt_no_total
import app.tandemforactual.ui.generated.resources.transactions_receipt_photo_attached
import app.tandemforactual.ui.generated.resources.transactions_receipt_photo_attached_detail
import app.tandemforactual.ui.generated.resources.transactions_receipt_photo_remove
import app.tandemforactual.ui.generated.resources.transactions_receipt_unreadable
import app.tandemforactual.ui.generated.resources.transactions_scan_receipt
import app.tandemforactual.ui.generated.resources.transactions_take_photo
import com.composables.icons.lucide.Camera
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.ReceiptText
import com.composables.icons.lucide.Scan
import com.composables.icons.lucide.X
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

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

/** Scans a receipt into the new transaction, also when one was asked for, shared or dropped before the form opened. */
@Composable
internal fun rememberTransactionReceiptScan(
    state: AppState,
    mobileSession: TandemMobileSession,
    onScanRequested: () -> Unit,
): TransactionReceiptScanState {
    val scan = remember { TransactionReceiptScanState() }
    val scanScope = rememberCoroutineScope()
    val unreadable = stringResource(Res.string.transactions_receipt_unreadable)
    val noTotal = stringResource(Res.string.transactions_receipt_no_total)
    val filledIn = stringResource(Res.string.transactions_receipt_filled_in)
    val photoSettings by remember(state.selectedBudgetId, mobileSession.databaseGeneration) {
        mobileSession.receiptPhotoSettings(state.selectedBudgetId)
    }.collectAsState(ReceiptPhotoSettings())
    scan.receiptScanner =
        rememberReceiptScanner(
            photo = photoSettings.takeIf { it.keep },
            onStarted = scan::started,
        ) { result ->
            if (!scan.wantsResult()) return@rememberReceiptScanner
            result.photo?.let { state.transactionReceiptPhoto = it }
            val lines = result.lines
            if (lines == null) {
                scan.scanningReceipt = false
                scan.receiptMessage = (result.errorMessage ?: unreadable) to InlineMessageKind.ERROR
                return@rememberReceiptScanner
            }
            val receipt = parseReceiptText(lines, platformTodayIsoDate())
            scan.receiptLines = lines
            scanScope.launch {
                fillNewTransaction(state, mobileSession, receipt.amountMinor, receipt.merchant, receipt.date)
                scan.scanningReceipt = false
                scan.receiptMessage =
                    if (receipt.isEmpty) {
                        noTotal to InlineMessageKind.WARNING
                    } else {
                        filledIn to InlineMessageKind.SUCCESS
                    }
            }
        }
    LaunchedEffect(state.receiptScanRequested) {
        if (state.receiptScanRequested) {
            state.receiptScanRequested = false
            delay(TandemMotion.ROUTE_MILLIS.toLong())
            onScanRequested()
            scan.start()
        }
    }
    LaunchedEffect(state.pendingReceiptPhoto) {
        val photo = state.pendingReceiptPhoto ?: return@LaunchedEffect
        state.pendingReceiptPhoto = null
        delay(TandemMotion.ROUTE_MILLIS.toLong())
        onScanRequested()
        scan.receiptScanner.readPhoto(photo)
    }
    SharedOrderEffect(state, mobileSession, scan)
    return scan
}

/** Fills the form from an order confirmation or e-receipt shared into Tandem, keeping its items for a split. */
@Composable
private fun SharedOrderEffect(
    state: AppState,
    mobileSession: TandemMobileSession,
    scan: TransactionReceiptScanState,
) {
    val filledIn = stringResource(Res.string.transactions_order_filled_in)
    LaunchedEffect(state.pendingOrderText) {
        val text = state.pendingOrderText ?: return@LaunchedEffect
        state.pendingOrderText = null
        delay(TandemMotion.ROUTE_MILLIS.toLong())
        val order = parseSharedOrder(text, platformTodayIsoDate()) ?: return@LaunchedEffect
        scan.receiptLines = order.lines
        val foreign = fillFromOrder(state, mobileSession, order)
        scan.receiptMessage =
            if (foreign == null) {
                filledIn to InlineMessageKind.SUCCESS
            } else {
                getString(Res.string.transactions_order_other_currency, foreign) to InlineMessageKind.WARNING
            }
    }
}

/** The "Scan receipt" button with its camera or library menu and the scan result message. */
@Composable
internal fun TransactionReceiptScanButton(
    scan: TransactionReceiptScanState,
    onBeforeScan: () -> Unit,
) {
    val palette = tandemPalette
    Box {
        TandemIconButton(
            Lucide.Scan,
            contentDescription =
                stringResource(if (scan.scanningReceipt) Res.string.transactions_reading_receipt else Res.string.transactions_scan_receipt),
            sizeDp = 48,
            enabled = !scan.scanningReceipt,
            tint = if (scan.scanningReceipt) palette.muted else palette.text,
            containerColor = palette.surface,
            borderColor = palette.border,
            shape = RoundedCornerShape(TandemShapes.medium),
        ) {
            onBeforeScan()
            scan.start()
        }
        TandemHeaderMenu(expanded = scan.showReceiptMenu, onDismiss = { scan.showReceiptMenu = false }) {
            HeaderMenuAction(Lucide.Camera, stringResource(Res.string.transactions_take_photo)) {
                scan.showReceiptMenu = false
                scan.receiptScanner.takePhoto()
            }
            HeaderMenuAction(Lucide.Image, stringResource(Res.string.account_icon_choose_photo)) {
                scan.showReceiptMenu = false
                scan.receiptScanner.choosePhoto()
            }
        }
    }
}

/** What the last receipt scan found, or why it couldn't read the receipt. */
@Composable
internal fun TransactionReceiptScanMessage(scan: TransactionReceiptScanState) {
    AnimatedReveal(visible = scan.receiptMessage != null) {
        scan.receiptMessage?.let { (text, kind) ->
            InlineMessage(text, kind, owner = FeedbackMessageOwner.Action("transaction.receipt"))
        }
    }
}

/** The scanned receipt photo the new transaction keeps once saved: tap to look at it, or leave it out. */
@Composable
internal fun NewTransactionReceiptPhoto(state: AppState) {
    val photo = rememberReceiptPhotoImage(state.transactionReceiptPhoto)
    var viewing by remember { mutableStateOf<ImageBitmap?>(null) }
    AnimatedReveal(visible = state.transactionReceiptPhoto != null) {
        SectionCard(title = "") {
            ListRow(
                stringResource(Res.string.transactions_receipt_photo_attached),
                subtitle = stringResource(Res.string.transactions_receipt_photo_attached_detail),
                leading = RowLeading.Icon(Lucide.ReceiptText),
                onClick = { viewing = photo },
                trailingContent = {
                    TandemIconButton(Lucide.X, stringResource(Res.string.transactions_receipt_photo_remove)) {
                        state.transactionReceiptPhoto = null
                    }
                },
            )
        }
    }
    ReceiptPhotoViewer(viewing, onDismiss = { viewing = null })
}
