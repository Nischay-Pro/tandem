@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.planning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.planning.PaySchedule
import app.tandemforactual.ui.core.format.shortWeekdayName
import app.tandemforactual.ui.core.format.weekdaysInLocaleOrder
import app.tandemforactual.ui.core.ui.ScheduleChoiceField
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.inputs.PillGrid
import app.tandemforactual.ui.design.sheets.ConfirmedDestructiveButton
import app.tandemforactual.ui.design.sheets.DestructiveConfirmation
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.paycheck_day_option
import app.tandemforactual.ui.generated.resources.paycheck_last_day_option
import app.tandemforactual.ui.generated.resources.paycheck_payday_weekday
import app.tandemforactual.ui.generated.resources.paycheck_remove
import app.tandemforactual.ui.generated.resources.paycheck_remove_keep
import app.tandemforactual.ui.generated.resources.paycheck_remove_message
import app.tandemforactual.ui.generated.resources.paycheck_remove_title
import app.tandemforactual.ui.generated.resources.paycheck_save
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PayScheduleActions(
    removable: Boolean,
    readOnly: Boolean,
    saving: Boolean,
    onDelete: () -> Unit,
    onSave: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        if (removable) PayScheduleRemoveButton(Modifier.weight(1f), !readOnly && !saving, onDelete)
        TandemActionButton(
            stringResource(Res.string.paycheck_save),
            TandemActionButtonTone.PRIMARY,
            Modifier.weight(1f),
            enabled = !readOnly,
            loading = saving,
            onClick = onSave,
        )
    }
}

@Composable
private fun PayScheduleRemoveButton(
    modifier: Modifier,
    enabled: Boolean,
    onDelete: () -> Unit,
) {
    ConfirmedDestructiveButton(
        stringResource(Res.string.paycheck_remove),
        DestructiveConfirmation(
            stringResource(Res.string.paycheck_remove_title),
            stringResource(Res.string.paycheck_remove_message),
            stringResource(Res.string.paycheck_remove),
            stringResource(Res.string.paycheck_remove_keep),
        ),
        modifier,
        enabled = enabled,
        onConfirm = onDelete,
    )
}

@Composable
internal fun SheetLabel(text: String) {
    Text(text, color = tandemPalette.text, fontSize = TandemTypography.label, fontWeight = FontWeight.SemiBold)
}

/** The weekday weekly pay lands on, in the locale's week order. */
@Composable
internal fun WeekdayPicker(
    weekday: Int,
    onSelect: (Int) -> Unit,
) {
    SheetLabel(stringResource(Res.string.paycheck_payday_weekday))
    PillGrid(weekdaysInLocaleOrder().map { it to shortWeekdayName(it) }, weekday, onSelect, columns = 4)
}

/** One of the two days of the month pay arrives on, from the 1st to the last day. */
@Composable
internal fun PayDayField(
    label: StringResource,
    day: Int,
    onSelect: (Int) -> Unit,
) {
    val options = (1..PaySchedule.LAST_DAY).map { it.toString() to payDayOption(it) }
    ScheduleChoiceField(stringResource(label), payDayOption(day), options) { onSelect(it.toInt()) }
}

@Composable
private fun payDayOption(day: Int): String =
    if (day ==
        PaySchedule.LAST_DAY
    ) {
        stringResource(Res.string.paycheck_last_day_option)
    } else {
        stringResource(Res.string.paycheck_day_option, day)
    }
