@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.tandemforactual.data.planning.ReceiptPhotoQuality
import app.tandemforactual.data.planning.ReceiptPhotoSettings
import app.tandemforactual.data.planning.ReceiptPhotoUsage
import app.tandemforactual.data.store.isDemoBudgetId
import app.tandemforactual.ui.core.BYTES_PER_KILOBYTE
import app.tandemforactual.ui.core.BYTES_PER_MEGABYTE
import app.tandemforactual.ui.core.format.fileSize
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.session.planning.deleteAllReceiptPhotos
import app.tandemforactual.ui.core.session.planning.receiptPhotoSettings
import app.tandemforactual.ui.core.session.planning.receiptPhotoTargetBytes
import app.tandemforactual.ui.core.session.planning.receiptPhotoUsage
import app.tandemforactual.ui.core.session.planning.receiptPhotosWaiting
import app.tandemforactual.ui.core.session.planning.saveReceiptPhotoSettings
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.sheets.DestructiveConfirmationDialog
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_dot_pair
import app.tandemforactual.ui.generated.resources.settings_receipts_age
import app.tandemforactual.ui.generated.resources.settings_receipts_age_months
import app.tandemforactual.ui.generated.resources.settings_receipts_age_never
import app.tandemforactual.ui.generated.resources.settings_receipts_backups
import app.tandemforactual.ui.generated.resources.settings_receipts_backups_detail
import app.tandemforactual.ui.generated.resources.settings_receipts_colour
import app.tandemforactual.ui.generated.resources.settings_receipts_colour_full
import app.tandemforactual.ui.generated.resources.settings_receipts_colour_grey
import app.tandemforactual.ui.generated.resources.settings_receipts_delete_all
import app.tandemforactual.ui.generated.resources.settings_receipts_delete_all_confirm
import app.tandemforactual.ui.generated.resources.settings_receipts_delete_all_detail
import app.tandemforactual.ui.generated.resources.settings_receipts_delete_all_message
import app.tandemforactual.ui.generated.resources.settings_receipts_delete_all_title
import app.tandemforactual.ui.generated.resources.settings_receipts_detail
import app.tandemforactual.ui.generated.resources.settings_receipts_due_between
import app.tandemforactual.ui.generated.resources.settings_receipts_due_detail
import app.tandemforactual.ui.generated.resources.settings_receipts_due_keep
import app.tandemforactual.ui.generated.resources.settings_receipts_due_keep_detail
import app.tandemforactual.ui.generated.resources.settings_receipts_due_on
import app.tandemforactual.ui.generated.resources.settings_receipts_due_remove
import app.tandemforactual.ui.generated.resources.settings_receipts_due_remove_detail
import app.tandemforactual.ui.generated.resources.settings_receipts_due_title
import app.tandemforactual.ui.generated.resources.settings_receipts_keep
import app.tandemforactual.ui.generated.resources.settings_receipts_keep_detail
import app.tandemforactual.ui.generated.resources.settings_receipts_keeping
import app.tandemforactual.ui.generated.resources.settings_receipts_limit
import app.tandemforactual.ui.generated.resources.settings_receipts_limit_gb
import app.tandemforactual.ui.generated.resources.settings_receipts_limit_mb
import app.tandemforactual.ui.generated.resources.settings_receipts_limit_none
import app.tandemforactual.ui.generated.resources.settings_receipts_limit_server
import app.tandemforactual.ui.generated.resources.settings_receipts_quality
import app.tandemforactual.ui.generated.resources.settings_receipts_quality_high
import app.tandemforactual.ui.generated.resources.settings_receipts_quality_small
import app.tandemforactual.ui.generated.resources.settings_receipts_quality_standard
import app.tandemforactual.ui.generated.resources.settings_receipts_row_age
import app.tandemforactual.ui.generated.resources.settings_receipts_row_age_never
import app.tandemforactual.ui.generated.resources.settings_receipts_row_off
import app.tandemforactual.ui.generated.resources.settings_receipts_row_usage
import app.tandemforactual.ui.generated.resources.settings_receipts_unavailable_detail
import app.tandemforactual.ui.generated.resources.settings_receipts_unavailable_title
import app.tandemforactual.ui.generated.resources.settings_receipts_usage
import app.tandemforactual.ui.generated.resources.setup_cancel
import com.composables.icons.lucide.Archive
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.HardDrive
import com.composables.icons.lucide.Image
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.Trash2
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** How long receipt photos can be kept, in months; 0 keeps them until they're removed. */
internal val RECEIPT_PHOTO_KEEP_MONTHS = listOf(0, 3, 6, 12, 24)

/** The storage limits offered for receipt photos, in megabytes; 0 sets no limit. */
internal val RECEIPT_PHOTO_LIMITS_MB = listOf(100, 250, 500, 1_024, 0)

/** The receipt photos [serverBytes] of extension sync storage hold, since a photo takes about 16/9 of its size once sealed and encoded. */
internal fun receiptPhotoServerRoom(serverBytes: Long): Long = serverBytes / SEALED_SIZE_NUMERATOR * SEALED_SIZE_DENOMINATOR

/**
 * Whether photos kept up to [limitMegabytes] (0 for no limit) could outgrow what the server's extension sync stores for
 * the budget; false while that's unknown.
 */
internal fun receiptPhotosOutgrowServer(
    limitMegabytes: Int,
    serverBytes: Long?,
): Boolean = serverBytes != null && (limitMegabytes == 0 || limitMegabytes * BYTES_PER_MEGABYTE > receiptPhotoServerRoom(serverBytes))

/** What the photos take now and roughly what 100 more would, from their average size or the chosen size's target. */
internal fun receiptPhotoEstimate(
    usage: ReceiptPhotoUsage,
    quality: ReceiptPhotoQuality,
): Long = ESTIMATED_PHOTO_COUNT * if (usage.count > 0) usage.bytes / usage.count else receiptPhotoTargetBytes(quality).toLong()

/** Receipt photos belong to one of your own budgets: never the sample, and not while no budget is open. */
internal fun receiptPhotosAvailable(budgetId: String): Boolean = budgetId.isNotBlank() && !isDemoBudgetId(budgetId)

/** The receipt photos page: whether photos are kept, how large, for how long and where they go, and the space they use. */
@Composable
internal fun ReceiptPhotosScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val budgetId = state.selectedBudgetId
    val due by remember(budgetId, mobileSession.databaseGeneration) {
        mobileSession.receiptPhotosWaiting(budgetId)
    }.collectAsState(null)
    PageColumn {
        if (receiptPhotosAvailable(budgetId)) {
            due?.let { ReceiptPhotosWaitingSection(state, budgetId, mobileSession, it) }
            ReceiptPhotosSection(state, mobileSession)
        } else {
            EmptyStateCard(
                stringResource(Res.string.settings_receipts_unavailable_title),
                stringResource(Res.string.settings_receipts_unavailable_detail),
            )
        }
    }
}

/** What the Settings row says: whether photos are kept, their colour and age limit, and what they take now. */
@Composable
internal fun receiptPhotosSummary(
    state: AppState,
    mobileSession: TandemMobileSession,
): String {
    val budgetId = state.selectedBudgetId
    val settings by remember(budgetId, mobileSession.databaseGeneration) {
        mobileSession.receiptPhotoSettings(budgetId)
    }.collectAsState(ReceiptPhotoSettings())
    val usage by remember(budgetId, mobileSession.databaseGeneration) {
        mobileSession.receiptPhotoUsage(budgetId)
    }.collectAsState(ReceiptPhotoUsage(0, 0))
    val kept =
        if (settings.keep) {
            stringResource(
                Res.string.session_dot_pair,
                stringResource(if (settings.colour) Res.string.settings_receipts_colour_full else Res.string.settings_receipts_colour_grey),
                if (settings.keepMonths == 0) {
                    stringResource(Res.string.settings_receipts_row_age_never)
                } else {
                    pluralStringResource(Res.plurals.settings_receipts_row_age, settings.keepMonths, settings.keepMonths)
                },
            )
        } else {
            stringResource(Res.string.settings_receipts_row_off)
        }
    if (usage.count == 0) return kept
    val count = formatInteger(usage.count)
    val used = pluralStringResource(Res.plurals.settings_receipts_row_usage, usage.count, count, fileSize(usage.bytes).resolve())
    return stringResource(Res.string.session_dot_pair, kept, used)
}

@Composable
private fun ReceiptPhotosSection(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val budgetId = state.selectedBudgetId
    val settings by remember(budgetId, mobileSession.databaseGeneration) {
        mobileSession.receiptPhotoSettings(budgetId)
    }.collectAsState(ReceiptPhotoSettings())
    val usage by remember(budgetId, mobileSession.databaseGeneration) {
        mobileSession.receiptPhotoUsage(budgetId)
    }.collectAsState(ReceiptPhotoUsage(0, 0))
    val scope = rememberCoroutineScope()
    val save = { next: ReceiptPhotoSettings ->
        scope.launch { mobileSession.finishing(budgetId) { budget -> mobileSession.saveReceiptPhotoSettings(budget, next) } }
    }
    var confirmingDelete by remember { mutableStateOf(false) }
    SectionCard(
        stringResource(Res.string.settings_receipts_keeping),
        pluralStringResource(
            Res.plurals.settings_receipts_usage,
            usage.count,
            formatInteger(usage.count),
            fileSize(usage.bytes).resolve(),
            fileSize(receiptPhotoEstimate(usage, settings.quality)).resolve(),
        ),
        animateDetail = true,
    ) {
        ToggleRow(
            stringResource(Res.string.settings_receipts_keep),
            stringResource(Res.string.settings_receipts_keep_detail),
            settings.keep,
            enabled = !state.readOnlyMode,
            leadingIcon = Lucide.Image,
        ) { save(settings.copy(keep = it)) }
        AnimatedReveal(visible = settings.keep) {
            Column { ReceiptPhotoChoices(state, settings, mobileSession.planning.serverBudgetBytes) { save(it) } }
        }
        if (usage.count > 0) {
            DividerLine()
            ListRow(
                stringResource(Res.string.settings_receipts_delete_all),
                stringResource(Res.string.settings_receipts_delete_all_detail),
                leading = RowLeading.Icon(Lucide.Trash2),
                options = ListRowOptions(muted = state.readOnlyMode, showChevron = false),
                onClick = if (state.readOnlyMode) null else ({ confirmingDelete = true }),
            )
        }
        SectionCardBody { InlineMessage(stringResource(Res.string.settings_receipts_detail), InlineMessageKind.INFO) }
    }
    if (confirmingDelete) {
        DestructiveConfirmationDialog(
            title = stringResource(Res.string.settings_receipts_delete_all_title),
            message = stringResource(Res.string.settings_receipts_delete_all_message),
            confirmLabel = stringResource(Res.string.settings_receipts_delete_all_confirm),
            dismissLabel = stringResource(Res.string.setup_cancel),
            onDismissRequest = { confirmingDelete = false },
        ) {
            confirmingDelete = false
            scope.launch { mobileSession.deletePhotos(budgetId) }
        }
    }
}

@Composable
private fun QualityAndColourChoices(
    settings: ReceiptPhotoSettings,
    editable: Boolean,
    onChange: (ReceiptPhotoSettings) -> Unit,
) {
    DividerLine()
    ChoiceSettingRow(
        stringResource(Res.string.settings_receipts_quality),
        Lucide.HardDrive,
        listOf(
            ReceiptPhotoQuality.SMALL.name to stringResource(Res.string.settings_receipts_quality_small),
            ReceiptPhotoQuality.STANDARD.name to stringResource(Res.string.settings_receipts_quality_standard),
            ReceiptPhotoQuality.HIGH.name to stringResource(Res.string.settings_receipts_quality_high),
        ),
        settings.quality.name,
        enabled = editable,
    ) { name -> onChange(settings.copy(quality = ReceiptPhotoQuality.valueOf(name))) }
    DividerLine()
    ChoiceSettingRow(
        stringResource(Res.string.settings_receipts_colour),
        Lucide.Palette,
        listOf(
            "grey" to stringResource(Res.string.settings_receipts_colour_grey),
            "colour" to stringResource(Res.string.settings_receipts_colour_full),
        ),
        if (settings.colour) "colour" else "grey",
        enabled = editable,
    ) { onChange(settings.copy(colour = it == "colour")) }
}

@Composable
private fun ReceiptPhotoChoices(
    state: AppState,
    settings: ReceiptPhotoSettings,
    serverBytes: Long?,
    onChange: (ReceiptPhotoSettings) -> Unit,
) {
    val editable = !state.readOnlyMode
    QualityAndColourChoices(settings, editable, onChange)
    DividerLine()
    ChoiceSettingRow(
        stringResource(Res.string.settings_receipts_age),
        Lucide.CalendarClock,
        RECEIPT_PHOTO_KEEP_MONTHS.map { months ->
            months.toString() to
                if (months == 0) {
                    stringResource(Res.string.settings_receipts_age_never)
                } else {
                    pluralStringResource(Res.plurals.settings_receipts_age_months, months, months)
                }
        },
        settings.keepMonths.toString(),
        enabled = editable,
    ) { onChange(settings.copy(keepMonths = it.toInt())) }
    DividerLine()
    ChoiceSettingRow(
        stringResource(Res.string.settings_receipts_limit),
        Lucide.Archive,
        RECEIPT_PHOTO_LIMITS_MB.map { megabytes -> megabytes.toString() to receiptPhotoLimitLabel(megabytes) },
        settings.limitMegabytes.toString(),
        enabled = editable,
    ) { onChange(settings.copy(limitMegabytes = it.toInt())) }
    AnimatedReveal(visible = receiptPhotosOutgrowServer(settings.limitMegabytes, serverBytes)) {
        SectionCardBody {
            InlineMessage(
                stringResource(Res.string.settings_receipts_limit_server, fileSize(receiptPhotoServerRoom(serverBytes ?: 0L)).resolve()),
                InlineMessageKind.WARNING,
            )
        }
    }
    DividerLine()
    ToggleRow(
        stringResource(Res.string.settings_receipts_backups),
        stringResource(Res.string.settings_receipts_backups_detail),
        settings.includeInBackups,
        enabled = !state.readOnlyMode,
        leadingIcon = Lucide.Archive,
    ) { onChange(settings.copy(includeInBackups = it)) }
}

@Composable
private fun receiptPhotoLimitLabel(megabytes: Int): String =
    when {
        megabytes == 0 -> stringResource(Res.string.settings_receipts_limit_none)
        megabytes % BYTES_PER_KILOBYTE == 0 -> stringResource(Res.string.settings_receipts_limit_gb, megabytes / BYTES_PER_KILOBYTE)
        else -> stringResource(Res.string.settings_receipts_limit_mb, megabytes)
    }

private const val SEALED_SIZE_NUMERATOR = 16

private const val SEALED_SIZE_DENOMINATOR = 9

private const val ESTIMATED_PHOTO_COUNT = 100

private suspend fun TandemMobileSession.deletePhotos(budgetId: String) {
    finishing(budgetId, failed = { removed: Int? -> removed == null }) { budget -> deleteAllReceiptPhotos(budget) }
}
