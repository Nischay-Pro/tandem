@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.banking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.actual.ActualBankSync
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.platformDeviceSeparators
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.currentNumberKeypad
import app.tandemforactual.ui.design.templates.wholeSpec
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bank_loading
import app.tandemforactual.ui.generated.resources.bank_sync_accounts
import app.tandemforactual.ui.generated.resources.bank_sync_custom
import app.tandemforactual.ui.generated.resources.bank_sync_detail
import app.tandemforactual.ui.generated.resources.bank_sync_every
import app.tandemforactual.ui.generated.resources.bank_sync_every_12_hours
import app.tandemforactual.ui.generated.resources.bank_sync_every_day
import app.tandemforactual.ui.generated.resources.bank_sync_every_days
import app.tandemforactual.ui.generated.resources.bank_sync_every_hours
import app.tandemforactual.ui.generated.resources.bank_sync_every_minutes
import app.tandemforactual.ui.generated.resources.bank_sync_every_week
import app.tandemforactual.ui.generated.resources.bank_sync_every_weeks
import app.tandemforactual.ui.generated.resources.bank_sync_load_failed
import app.tandemforactual.ui.generated.resources.bank_sync_minimum
import app.tandemforactual.ui.generated.resources.bank_sync_never
import app.tandemforactual.ui.generated.resources.bank_sync_refresh_failed
import app.tandemforactual.ui.generated.resources.bank_sync_save
import app.tandemforactual.ui.generated.resources.bank_sync_save_interval
import app.tandemforactual.ui.generated.resources.bank_sync_title
import app.tandemforactual.ui.generated.resources.bank_sync_unavailable
import app.tandemforactual.ui.generated.resources.bank_sync_unit_days
import app.tandemforactual.ui.generated.resources.bank_sync_unit_hours
import app.tandemforactual.ui.generated.resources.bank_sync_unit_minutes
import app.tandemforactual.ui.generated.resources.bank_sync_unit_weeks
import app.tandemforactual.ui.generated.resources.bank_try_again
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Actual's presets for Automatic syncing, in minutes; 0 is Never. */
internal val SYNC_INTERVAL_PRESETS =
    listOf(
        0 to Res.string.bank_sync_never,
        720 to Res.string.bank_sync_every_12_hours,
        1_440 to Res.string.bank_sync_every_day,
        10_080 to Res.string.bank_sync_every_week,
    )

/** A unit a custom interval can use: its length in minutes, how an interval of it reads, and its name. */
internal data class SyncIntervalUnit(
    val minutes: Int,
    val every: PluralStringResource,
    val name: StringResource,
)

/** Units a custom interval can use, largest first, as Actual offers them. */
internal val SYNC_INTERVAL_UNITS =
    listOf(
        SyncIntervalUnit(10_080, Res.plurals.bank_sync_every_weeks, Res.string.bank_sync_unit_weeks),
        SyncIntervalUnit(1_440, Res.plurals.bank_sync_every_days, Res.string.bank_sync_unit_days),
        SyncIntervalUnit(60, Res.plurals.bank_sync_every_hours, Res.string.bank_sync_unit_hours),
        SyncIntervalUnit(1, Res.plurals.bank_sync_every_minutes, Res.string.bank_sync_unit_minutes),
    )

/** How Actual names an interval: a preset's name, else "Every 90 minutes" in the largest unit that divides evenly. */
internal fun syncIntervalLabel(minutes: Int): UiText {
    SYNC_INTERVAL_PRESETS.firstOrNull { it.first == minutes }?.let { return uiText(it.second) }
    val unit = SYNC_INTERVAL_UNITS.first { minutes % it.minutes == 0 }
    val count = minutes / unit.minutes
    return pluralUiText(unit.every, count, count)
}

/** Whether [minutes] is an interval none of the presets offer, so the dialog opens on the custom choice. */
internal fun isCustomSyncInterval(minutes: Int): Boolean = SYNC_INTERVAL_PRESETS.none { it.first == minutes }

/** A custom interval in minutes, at least Actual's 15-minute floor; null when [count] isn't a whole number. */
internal fun customSyncInterval(
    count: String,
    unitMinutes: Int,
): Int? =
    count
        .trim()
        .toIntOrNull()
        ?.takeIf { it >= 1 }
        ?.let { maxOf(it * unitMinutes, ActualBankSync.MIN_SYNC_INTERVAL_MINUTES) }

/** Actual's Automatic syncing: how often linked accounts download new transactions, in the foreground and in background sync. */
@Composable
internal fun BankSyncScheduleCard(
    minutes: Int?,
    enabled: Boolean,
    loadState: BankDataLoadState,
    onRetry: () -> Unit,
    onChoose: (Int) -> Unit,
) {
    var choosing by remember { mutableStateOf(false) }
    val placeholder = if (loadState == BankDataLoadState.LOADING) Res.string.bank_loading else Res.string.bank_sync_unavailable
    SectionCard(
        stringResource(Res.string.bank_sync_title),
        stringResource(Res.string.bank_sync_detail),
    ) {
        ListRow(
            stringResource(Res.string.bank_sync_accounts),
            null,
            minutes?.let { syncIntervalLabel(it).resolve() } ?: stringResource(placeholder),
            leading = RowLeading.Icon(Lucide.Clock),
            onClick = if (enabled && minutes != null) ({ choosing = true }) else null,
        )
        if (loadState == BankDataLoadState.FAILED) {
            InlineMessage(
                if (minutes == null) {
                    stringResource(Res.string.bank_sync_load_failed)
                } else {
                    stringResource(Res.string.bank_sync_refresh_failed)
                },
                InlineMessageKind.ERROR,
            )
            ListRow(
                stringResource(Res.string.bank_try_again),
                leading = RowLeading.Icon(Lucide.Clock),
                options = ListRowOptions(showChevron = false),
                onClick = onRetry,
            )
        }
    }
    SyncIntervalDialog(choosing, minutes ?: 0, onDismiss = { choosing = false }) {
        choosing = false
        onChoose(it)
    }
}

@Composable
private fun SyncIntervalDialog(
    visible: Boolean,
    current: Int,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
) {
    var custom by remember { mutableStateOf(isCustomSyncInterval(current)) }
    LaunchedEffect(visible) { if (visible) custom = isCustomSyncInterval(current) }
    ProvideNumberKeypad(platformDeviceSeparators()) {
        TandemChoiceDialog(visible = visible, onDismissRequest = onDismiss) {
            SheetCard(
                spacing = TandemSpacing.small,
                header = {
                    TandemModalHeader(stringResource(Res.string.bank_sync_accounts), onClose = onDismiss)
                },
                actions = { NumberKeypadSlot() },
            ) {
                SYNC_INTERVAL_PRESETS.forEach { (minutes, label) ->
                    IntervalRow(stringResource(label), selected = !custom && minutes == current) { onPick(minutes) }
                }
                DividerLine()
                IntervalRow(stringResource(Res.string.bank_sync_custom), selected = custom) { custom = true }
                AnimatedReveal(custom) { CustomInterval(current, onPick) }
            }
        }
    }
}

@Composable
private fun IntervalRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
): Unit =
    ListRow(
        label,
        leading = RowLeading.Icon(Lucide.Check.takeIf { selected } ?: Lucide.Clock),
        options = ListRowOptions(showChevron = false),
        onClick = onClick,
    )

@Composable
private fun CustomInterval(
    current: Int,
    onPick: (Int) -> Unit,
) {
    val start = if (current > 0) SYNC_INTERVAL_UNITS.first { current % it.minutes == 0 } else SYNC_INTERVAL_UNITS.first { it.minutes == 60 }
    var unit by remember(current) { mutableStateOf(start.minutes) }
    var count by remember(current) { mutableStateOf(if (current > 0) (current / start.minutes).toString() else "2") }
    val keypad = currentNumberKeypad()
    val minutes = customSyncInterval(count, unit)
    val raised = count.trim().toIntOrNull()?.let { it * unit < ActualBankSync.MIN_SYNC_INTERVAL_MINUTES } == true
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
        FormNumberField(
            "bank.interval",
            stringResource(Res.string.bank_sync_every),
            wholeSpec(MAX_SYNC_INTERVAL_DIGITS),
            count.ifEmpty { null },
            { count = it.orEmpty() },
        )
        WrappingFilterPills(SYNC_INTERVAL_UNITS.reversed().map { it.minutes to stringResource(it.name) }, unit, { unit = it })
        if (raised) {
            Text(
                stringResource(Res.string.bank_sync_minimum, ActualBankSync.MIN_SYNC_INTERVAL_MINUTES),
                color = tandemPalette.muted,
                fontSize = TandemTypography.label,
            )
        }
        TandemActionButton(
            minutes?.let { stringResource(Res.string.bank_sync_save_interval, syncIntervalLabel(it).resolve()) }
                ?: stringResource(Res.string.bank_sync_save),
            TandemActionButtonTone.PRIMARY,
            Modifier.fillMaxWidth(),
            enabled = minutes != null,
        ) {
            if (keypad.commit()) customSyncInterval(count, unit)?.let(onPick)
        }
    }
}

private const val MAX_SYNC_INTERVAL_DIGITS = 4
