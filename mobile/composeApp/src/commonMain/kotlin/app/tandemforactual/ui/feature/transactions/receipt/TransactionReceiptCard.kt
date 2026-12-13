@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.transactions.receipt

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.planning.ReceiptPhotoSettings
import app.tandemforactual.data.store.findRecord
import app.tandemforactual.ui.core.IMPORTED_ID_FIELD
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.loadReceiptPhoto
import app.tandemforactual.ui.core.session.planning.receiptPhotoKeys
import app.tandemforactual.ui.core.session.planning.receiptPhotoSettings
import app.tandemforactual.ui.core.session.planning.receiptPhotoVersions
import app.tandemforactual.ui.core.session.planning.removeReceiptPhoto
import app.tandemforactual.ui.core.session.planning.saveReceiptPhoto
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.stringValue
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.FeedbackMessageOwner
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.setup_cancel
import app.tandemforactual.ui.generated.resources.transactions_receipt_photo
import app.tandemforactual.ui.generated.resources.transactions_receipt_photo_add
import app.tandemforactual.ui.generated.resources.transactions_receipt_photo_add_detail
import app.tandemforactual.ui.generated.resources.transactions_receipt_photo_failed
import app.tandemforactual.ui.generated.resources.transactions_receipt_photo_remove
import app.tandemforactual.ui.generated.resources.transactions_receipt_photo_remove_message
import app.tandemforactual.ui.generated.resources.transactions_receipt_photo_remove_title
import app.tandemforactual.ui.generated.resources.transactions_receipt_photo_replace
import app.tandemforactual.ui.generated.resources.transactions_receipt_photo_saving
import com.composables.icons.lucide.ImagePlus
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private val RECEIPT_TILE_HEIGHT = 220.dp

/** A transaction's receipt photo, kept on a split's parent, with ways to add, view, replace or remove it. Tandem keeps it; Actual never sees it. */
@Composable
internal fun TransactionReceiptCard(
    state: AppState,
    mobileSession: TandemMobileSession,
    transactionId: String,
) {
    val budgetId = state.selectedBudgetId
    val keys by produceState(receiptPhotoKeys(transactionId, null), budgetId, transactionId) {
        val importedId =
            mobileSession.repository
                ?.findRecord(
                    budgetId,
                    "transaction",
                    transactionId,
                )?.recordBody()
                ?.stringValue(IMPORTED_ID_FIELD)
        value = receiptPhotoKeys(transactionId, importedId)
    }
    val versions by remember(budgetId, mobileSession.databaseGeneration) {
        mobileSession.receiptPhotoVersions(budgetId)
    }.collectAsState(emptyMap())
    val settings by remember(budgetId, mobileSession.databaseGeneration) {
        mobileSession.receiptPhotoSettings(budgetId)
    }.collectAsState(ReceiptPhotoSettings())
    val version = keys.firstNotNullOfOrNull { versions[it] }
    val canAdd = settings.keep && !state.readOnlyMode
    if (version == null && !canAdd) return
    val jpeg by produceState<ByteArray?>(null, keys, version) {
        value = version?.let { mobileSession.loadReceiptPhoto(budgetId, keys) }
    }
    val photo = rememberReceiptPhotoImage(jpeg)
    val actions = rememberReceiptPhotoActions(mobileSession, budgetId, keys, settings.takeIf { it.keep })
    var viewing by remember { mutableStateOf<ImageBitmap?>(null) }
    SectionCard(stringResource(Res.string.transactions_receipt_photo)) {
        if (version == null) {
            AddReceiptPhotoRow(actions)
        } else {
            SectionCardBody {
                ReceiptPhotoTile(photo, state.privacyModeEnabled, Modifier.fillMaxWidth().height(RECEIPT_TILE_HEIGHT)) { viewing = it }
                if (!state.readOnlyMode) ReceiptPhotoButtons(actions, canReplace = canAdd)
            }
        }
        AnimatedReveal(visible = actions.failed) {
            SectionCardBody {
                InlineMessage(
                    stringResource(Res.string.transactions_receipt_photo_failed),
                    InlineMessageKind.ERROR,
                    owner = FeedbackMessageOwner.Action("transaction.receipt-photo"),
                )
            }
        }
    }
    ReceiptPhotoViewer(viewing, onDismiss = { viewing = null })
    if (actions.confirmingRemove) RemoveReceiptPhotoDialog(actions)
}

@Composable
private fun AddReceiptPhotoRow(actions: ReceiptPhotoActions) {
    Box {
        ListRow(
            stringResource(
                if (actions.saving) Res.string.transactions_receipt_photo_saving else Res.string.transactions_receipt_photo_add,
            ),
            subtitle = stringResource(Res.string.transactions_receipt_photo_add_detail),
            leading = RowLeading.Icon(Lucide.ImagePlus),
            onClick = actions.source::start.takeUnless { actions.saving },
        )
        actions.source.Menu()
    }
}

@Composable
private fun RemoveReceiptPhotoDialog(actions: ReceiptPhotoActions) {
    DestructiveConfirmationDialog(
        title = stringResource(Res.string.transactions_receipt_photo_remove_title),
        message = stringResource(Res.string.transactions_receipt_photo_remove_message),
        confirmLabel = stringResource(Res.string.transactions_receipt_photo_remove),
        dismissLabel = stringResource(Res.string.setup_cancel),
        onDismissRequest = { actions.confirmingRemove = false },
        onConfirm = actions::remove,
    )
}

@Composable
private fun ReceiptPhotoButtons(
    actions: ReceiptPhotoActions,
    canReplace: Boolean,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small), verticalAlignment = Alignment.CenterVertically) {
        if (canReplace) {
            Box(Modifier.weight(1f)) {
                TandemActionButton(
                    stringResource(Res.string.transactions_receipt_photo_replace),
                    TandemActionButtonTone.NEUTRAL,
                    Modifier.fillMaxWidth(),
                    loading = actions.saving,
                    onClick = actions.source::start,
                )
                actions.source.Menu()
            }
        }
        TandemActionButton(
            stringResource(Res.string.transactions_receipt_photo_remove),
            TandemActionButtonTone.DESTRUCTIVE,
            Modifier.weight(1f),
            enabled = !actions.saving,
        ) { actions.confirmingRemove = true }
    }
}

/** Saving, replacing and removing the photo, with whether a save is under way or just failed. */
private class ReceiptPhotoActions(
    private val save: suspend (ByteArray) -> Boolean,
    private val delete: suspend () -> Boolean,
    private val inScope: (suspend () -> Unit) -> Unit,
) {
    lateinit var source: ReceiptPhotoSource
    var saving by mutableStateOf(false)
    var failed by mutableStateOf(false)
    var confirmingRemove by mutableStateOf(false)

    fun started() {
        saving = true
        failed = false
    }

    fun picked(result: ReceiptScanResult) {
        val photo = result.photo
        if (photo == null) {
            saving = false
            failed = true
            return
        }
        inScope {
            failed = !save(photo)
            saving = false
        }
    }

    fun remove() {
        confirmingRemove = false
        inScope { failed = !delete() }
    }
}

@Composable
private fun rememberReceiptPhotoActions(
    mobileSession: TandemMobileSession,
    budgetId: String,
    keys: List<String>,
    photo: ReceiptPhotoSettings?,
): ReceiptPhotoActions {
    val scope = rememberCoroutineScope()
    val actions =
        remember(budgetId, keys) {
            ReceiptPhotoActions(
                save = { mobileSession.saveReceiptPhoto(budgetId, keys, it) },
                delete = { mobileSession.removeReceiptPhoto(budgetId, keys) },
                inScope = { block -> scope.launch { block() } },
            )
        }
    val scanner = rememberReceiptScanner(readText = false, photo = photo, onStarted = { actions.started() }, onResult = actions::picked)
    actions.source = remember(scanner) { ReceiptPhotoSource(scanner) }
    LaunchedEffect(keys) { actions.failed = false }
    return actions
}
