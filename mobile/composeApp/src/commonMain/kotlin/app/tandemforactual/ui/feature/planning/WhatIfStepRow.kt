@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.planning

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.amountOptions
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemModalHeader
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.sheets.TandemChoiceDialog
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.planning_what_if_amount_each_month
import app.tandemforactual.ui.generated.resources.planning_what_if_apply
import app.tandemforactual.ui.generated.resources.planning_what_if_custom_decrease
import app.tandemforactual.ui.generated.resources.planning_what_if_custom_increase
import app.tandemforactual.ui.generated.resources.planning_what_if_custom_less
import app.tandemforactual.ui.generated.resources.planning_what_if_custom_more
import app.tandemforactual.ui.generated.resources.planning_what_if_no_change
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.SlidersHorizontal
import org.jetbrains.compose.resources.stringResource

/** One row of change amounts, with a custom decrease at the start and a custom increase at the end. */
@Composable
internal fun WhatIfStepRow(
    title: String,
    state: AppState,
    steps: List<Long>,
    value: Long,
    onChange: (Long) -> Unit,
    onCustom: (increase: Boolean) -> Unit,
) {
    val noChange = stringResource(Res.string.planning_what_if_no_change)
    val customLess = stringResource(Res.string.planning_what_if_custom_less)
    val customMore = stringResource(Res.string.planning_what_if_custom_more)

    fun amount(change: Long) = formatCurrency(kotlin.math.abs(change), wholeAmountSettings(change, state.budgetDisplaySettings))

    fun label(change: Long) = if (change == 0L) noChange else (if (change > 0) "+" else "−") + amount(change)
    val options = stepOptions(steps, value, customLess, customMore, ::label)
    val selected = selectedStep(steps, value)
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Text(title, color = tandemPalette.text, fontSize = TandemTypography.body, fontWeight = FontWeight.Medium)
        WrappingFilterPills(options, selected, { choice ->
            when (choice) {
                WhatIfSteps.CUSTOM_LESS -> onCustom(false)
                WhatIfSteps.CUSTOM_MORE -> onCustom(true)
                else -> onChange(choice)
            }
        }, amountLabels = true)
    }
}

private fun stepOptions(
    steps: List<Long>,
    value: Long,
    customLess: String,
    customMore: String,
    label: (Long) -> String,
): List<Pair<Long, String>> {
    val isCustom = value !in steps
    return listOf(WhatIfSteps.CUSTOM_LESS to if (isCustom && value < 0) label(value) else customLess) +
        steps.map { it to label(it) } +
        (WhatIfSteps.CUSTOM_MORE to if (isCustom && value > 0) label(value) else customMore)
}

private fun selectedStep(
    steps: List<Long>,
    value: Long,
): Long =
    when {
        value in steps -> value
        value < 0 -> WhatIfSteps.CUSTOM_LESS
        else -> WhatIfSteps.CUSTOM_MORE
    }

/** Drops the fraction digits from [change] when it is a whole amount, in whatever format the budget uses. */
internal fun wholeAmountSettings(
    change: Long,
    settings: BudgetDisplaySettings?,
): BudgetDisplaySettings? = settings?.takeIf { change % HUNDREDTHS_PER_UNIT == 0L }?.copy(hideFraction = true) ?: settings

/** Asks for a custom monthly change; [increase] is null while the dialog is closed. */
@Composable
internal fun WhatIfAmountDialog(
    state: AppState,
    increase: Boolean?,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    var draft by remember(increase) { mutableStateOf("") }
    val settings = state.budgetDisplaySettings
    val amount = parseAmountMinorUnits(draft, settings)?.takeIf { it > 0 }
    TandemChoiceDialog(visible = increase != null, onDismissRequest = onDismiss) {
        SheetCard(
            header = {
                TandemModalHeader(
                    stringResource(
                        if (increase == true) Res.string.planning_what_if_custom_increase else Res.string.planning_what_if_custom_decrease,
                    ),
                    onClose = onDismiss,
                    leadingIcon = Lucide.SlidersHorizontal,
                )
            },
            actions = {
                TandemActionButton(
                    stringResource(Res.string.planning_what_if_apply),
                    TandemActionButtonTone.PRIMARY,
                    Modifier.fillMaxWidth(),
                    enabled = amount != null,
                ) {
                    amount?.let { onConfirm(if (increase == true) it else -it) }
                }
            },
        ) {
            TextFieldCard(
                stringResource(Res.string.planning_what_if_amount_each_month),
                draft,
                { draft = it },
                settings.amountOptions(),
            )
        }
    }
}
