package app.tandemforactual.ui.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import app.tandemforactual.data.planning.ReceiptPhotosDue
import app.tandemforactual.ui.core.format.formatDateAtEpochMilliseconds
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.planning.keepAllReceiptPhotos
import app.tandemforactual.ui.core.session.planning.removeWaitingReceiptPhotos
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.settings_receipts_due_between
import app.tandemforactual.ui.generated.resources.settings_receipts_due_detail
import app.tandemforactual.ui.generated.resources.settings_receipts_due_keep
import app.tandemforactual.ui.generated.resources.settings_receipts_due_keep_detail
import app.tandemforactual.ui.generated.resources.settings_receipts_due_on
import app.tandemforactual.ui.generated.resources.settings_receipts_due_remove
import app.tandemforactual.ui.generated.resources.settings_receipts_due_remove_detail
import app.tandemforactual.ui.generated.resources.settings_receipts_due_title
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Acknowledge due photos, or remove just the ones currently shown. */
@Composable
internal fun ReceiptPhotosWaitingSection(
    state: AppState,
    budgetId: String,
    mobileSession: TandemMobileSession,
    waiting: ReceiptPhotosDue,
) {
    val scope = rememberCoroutineScope()
    val count = waiting.keys.size
    val first = formatDateAtEpochMilliseconds(waiting.firstAddedAt)
    val last = formatDateAtEpochMilliseconds(waiting.lastAddedAt)
    val addedWhen =
        if (first == last) {
            stringResource(Res.string.settings_receipts_due_on, first)
        } else {
            stringResource(Res.string.settings_receipts_due_between, first, last)
        }
    SectionCard(
        stringResource(Res.string.settings_receipts_due_title),
        pluralStringResource(Res.plurals.settings_receipts_due_detail, count, formatInteger(count), addedWhen),
    ) {
        ListRow(
            stringResource(Res.string.settings_receipts_due_keep),
            stringResource(Res.string.settings_receipts_due_keep_detail),
            leading = RowLeading.Icon(Lucide.Image),
            options = ListRowOptions(muted = state.readOnlyMode, showChevron = false),
            onClick =
                if (state.readOnlyMode) {
                    null
                } else {
                    { scope.launch { mobileSession.finishing(budgetId) { budget -> mobileSession.keepAllReceiptPhotos(budget) } } }
                },
        )
        DividerLine()
        ListRow(
            stringResource(Res.string.settings_receipts_due_remove),
            stringResource(Res.string.settings_receipts_due_remove_detail),
            leading = RowLeading.Icon(Lucide.Trash2),
            options = ListRowOptions(muted = state.readOnlyMode, showChevron = false),
            onClick =
                if (state.readOnlyMode) {
                    null
                } else {
                    {
                        scope.launch {
                            mobileSession.finishing(budgetId) { budget -> mobileSession.removeWaitingReceiptPhotos(budget, waiting.keys) }
                        }
                    }
                },
        )
    }
}
