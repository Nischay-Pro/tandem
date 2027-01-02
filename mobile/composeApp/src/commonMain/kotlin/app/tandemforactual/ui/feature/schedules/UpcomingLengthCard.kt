@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.schedules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import app.tandemforactual.data.actual.UPCOMING_LENGTH_PRESETS
import app.tandemforactual.data.actual.UPCOMING_LENGTH_UNITS
import app.tandemforactual.data.actual.customUpcomingLengthParts
import app.tandemforactual.data.actual.isCustomUpcomingLength
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.platformDeviceSeparators
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.BudgetActionFeedbackMessage
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishingEdit
import app.tandemforactual.ui.core.session.schedules.setUpcomingLength
import app.tandemforactual.ui.core.session.schedules.upcomingLength
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.rememberBudgetChoice
import app.tandemforactual.ui.core.state.rememberBudgetFlag
import app.tandemforactual.ui.core.state.rememberBudgetText
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.sheets.SheetActions
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.SheetSecondary
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.FormNumberField
import app.tandemforactual.ui.design.templates.NumberKeypadSlot
import app.tandemforactual.ui.design.templates.ProvideNumberKeypad
import app.tandemforactual.ui.design.templates.wholeSpec
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_cancel
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_change
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_current_month
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_custom
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_days
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_detail
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_months
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_number
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_one_day
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_one_month
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_one_week
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_save
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_two_weeks
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_unit_days
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_unit_months
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_unit_weeks
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_unit_years
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_weeks
import app.tandemforactual.ui.generated.resources.schedules_upcoming_length_years
import app.tandemforactual.ui.generated.resources.session_upcoming_length_save_failed
import com.composables.icons.lucide.CalendarClock
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Actual's labels for its upcoming length presets, in the presets' order. */
private val PRESET_LABELS =
    listOf(
        Res.string.schedules_upcoming_length_one_day,
        Res.string.schedules_upcoming_length_one_week,
        Res.string.schedules_upcoming_length_two_weeks,
        Res.string.schedules_upcoming_length_one_month,
        Res.string.schedules_upcoming_length_current_month,
    )

/** Actual's names for the custom length units, in the units' order. */
private val UNIT_NAMES =
    listOf(
        Res.string.schedules_upcoming_length_unit_days,
        Res.string.schedules_upcoming_length_unit_weeks,
        Res.string.schedules_upcoming_length_unit_months,
        Res.string.schedules_upcoming_length_unit_years,
    )

/** How a custom length of each unit reads, such as "3 weeks", in the units' order. */
private val UNIT_COUNTS =
    listOf(
        Res.plurals.schedules_upcoming_length_days,
        Res.plurals.schedules_upcoming_length_weeks,
        Res.plurals.schedules_upcoming_length_months,
        Res.plurals.schedules_upcoming_length_years,
    )

private const val MAX_LENGTH_DIGITS = 3

/** What Actual's custom length control starts from when the saved length is a preset: one day. */
private const val CUSTOM_START = "custom"

/** A preset's label as Actual names it, a custom length as its number and unit, or "Custom length" for a unit Actual lacks. */
internal fun upcomingLengthLabel(length: String): UiText {
    val preset = UPCOMING_LENGTH_PRESETS.indexOf(length)
    val (count, unit) = customUpcomingLengthParts(length)
    val unitIndex = UPCOMING_LENGTH_UNITS.indexOf(unit)
    return when {
        preset >= 0 -> uiText(PRESET_LABELS[preset])
        unitIndex >= 0 -> pluralUiText(UNIT_COUNTS[unitIndex], count, count)
        else -> uiText(Res.string.schedules_upcoming_length_custom)
    }
}

/** A custom length as Actual saves it, such as `3-week`; null until [count] is a whole number of at least one. */
internal fun customUpcomingLength(
    count: String,
    unit: String,
): String? = count.toIntOrNull()?.takeIf { it >= 1 }?.let { "$it-$unit" }

/** Actual's Change upcoming length: how far ahead scheduled transactions show in an account's transactions. */
@Composable
internal fun UpcomingLengthCard(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val length = mobileSession.upcomingLength
    val budgetId = state.selectedBudgetId
    var choosing by rememberBudgetFlag(budgetId, "upcoming-length")
    var saveFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        SurfaceCard {
            ListRow(
                stringResource(Res.string.schedules_upcoming_length),
                null,
                upcomingLengthLabel(length).resolve(),
                leading = RowLeading.Icon(Lucide.CalendarClock),
                onClick = if (state.readOnlyMode) null else ({ choosing = true }),
            )
        }
        if (saveFailed) BudgetActionFeedbackMessage(mobileSession)
    }
    UpcomingLengthDialog(choosing, budgetId, length, onDismiss = { choosing = false }) { picked ->
        choosing = false
        val chosenIn = state.selectedBudgetId
        val password = state.encryptedPassword.takeIf { it.isNotBlank() }
        scope.launch {
            saveFailed =
                !mobileSession.finishingEdit(chosenIn, Res.string.session_upcoming_length_save_failed) { budget ->
                    mobileSession.setUpcomingLength(budget, picked, password)
                }
        }
    }
}

@Composable
private fun UpcomingLengthDialog(
    visible: Boolean,
    budgetId: String,
    current: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var chosen by rememberBudgetChoice(budgetId, "upcoming-length-chosen") { current }
    var custom by rememberBudgetFlag(budgetId, "upcoming-length-custom") { isCustomUpcomingLength(current) }
    var wasVisible by rememberBudgetFlag(budgetId, "upcoming-length-visible") { visible }
    LaunchedEffect(visible) {
        if (visible && !wasVisible) {
            chosen = current
            custom = isCustomUpcomingLength(current)
        }
        wasVisible = visible
    }
    ProvideNumberKeypad(platformDeviceSeparators()) { keypad ->
        TandemChoiceDialog(visible = visible, onDismissRequest = onDismiss) {
            SheetCard(
                spacing = TandemSpacing.small,
                header = {
                    TandemModalHeader(
                        stringResource(Res.string.schedules_upcoming_length_change),
                        onClose = onDismiss,
                    )
                },
                actions = {
                    NumberKeypadSlot()
                    LengthActions(canSave = chosen != null && chosen != current, onDismiss) {
                        if (keypad.commit()) chosen?.let(onSave)
                    }
                },
            ) {
                InlineMessage(stringResource(Res.string.schedules_upcoming_length_detail), InlineMessageKind.INFO)
                UPCOMING_LENGTH_PRESETS.forEachIndexed { index, preset ->
                    LengthRow(stringResource(PRESET_LABELS[index]), selected = !custom && preset == chosen) {
                        keypad.close()
                        custom = false
                        chosen = preset
                    }
                }
                DividerLine()
                LengthRow(stringResource(Res.string.schedules_upcoming_length_custom), selected = custom) { custom = true }
                AnimatedReveal(custom) { CustomLength(budgetId, current) { chosen = it } }
            }
        }
    }
}

@Composable
private fun LengthRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
): Unit =
    ListRow(
        label,
        leading = RowLeading.Icon(Lucide.Check.takeIf { selected } ?: Lucide.CalendarClock),
        options = ListRowOptions(showChevron = false),
        onClick = onClick,
    )

/** Actual's Save, enabled once the choice differs from the saved length, beside Cancel. */
@Composable
private fun LengthActions(
    canSave: Boolean,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    SheetActions(
        label = stringResource(Res.string.schedules_upcoming_length_save),
        onClick = { onSave() },
        enabled = canSave,
        secondary = SheetSecondary(stringResource(Res.string.schedules_upcoming_length_cancel), { onCancel() }),
    )
}

/** Actual's custom length: a number and a unit, reported as the length they make, or null while the number is unusable. */
@Composable
private fun CustomLength(
    budgetId: String,
    current: String,
    onChange: (String?) -> Unit,
) {
    val (startCount, startUnit) = customUpcomingLengthParts(current.takeIf(::isCustomUpcomingLength) ?: CUSTOM_START)
    var count by rememberBudgetText(budgetId, "upcoming-length-count", current) { startCount.toString() }
    var unit by rememberBudgetText(budgetId, "upcoming-length-unit", current) {
        startUnit.takeIf { it in UPCOMING_LENGTH_UNITS } ?: UPCOMING_LENGTH_UNITS.first()
    }
    LaunchedEffect(Unit) { onChange(customUpcomingLength(count, unit)) }
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
        FormNumberField(
            "length.count",
            stringResource(Res.string.schedules_upcoming_length_number),
            wholeSpec(MAX_LENGTH_DIGITS),
            count.ifEmpty { null },
            {
                count = it.orEmpty()
                onChange(customUpcomingLength(count, unit))
            },
        )
        val units = UPCOMING_LENGTH_UNITS.mapIndexed { index, choice -> choice to stringResource(UNIT_NAMES[index]) }
        WrappingFilterPills(units, unit, {
            unit = it
            onChange(customUpcomingLength(count, unit))
        })
    }
}
