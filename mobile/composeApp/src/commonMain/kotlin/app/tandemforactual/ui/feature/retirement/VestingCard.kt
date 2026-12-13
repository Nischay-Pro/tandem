@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import app.tandemforactual.data.regions.us.retirement.k401.Vesting
import app.tandemforactual.data.regions.us.retirement.k401.VestingStep
import app.tandemforactual.ui.core.BASIS_POINTS_PER_PERCENT
import app.tandemforactual.ui.core.MAX_PERCENT_DIGITS
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.PERCENT
import app.tandemforactual.ui.core.YEAR_LENGTH
import app.tandemforactual.ui.core.format.formatShortMonth
import app.tandemforactual.ui.core.format.formatShortMonthName
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.buttons.TandemIconButton
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.inputs.FilterPills
import app.tandemforactual.ui.design.inputs.PillGrid
import app.tandemforactual.ui.design.templates.TextFieldCard
import app.tandemforactual.ui.design.templates.TextFieldOptions
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_advanced
import app.tandemforactual.ui.generated.resources.retirement_vesting_add_step
import app.tandemforactual.ui.generated.resources.retirement_vesting_after_years
import app.tandemforactual.ui.generated.resources.retirement_vesting_intro
import app.tandemforactual.ui.generated.resources.retirement_vesting_month_joined
import app.tandemforactual.ui.generated.resources.retirement_vesting_remove_step
import app.tandemforactual.ui.generated.resources.retirement_vesting_schedule
import app.tandemforactual.ui.generated.resources.retirement_vesting_year_joined
import app.tandemforactual.ui.generated.resources.retirement_vesting_yours_percent
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.Trash2
import org.jetbrains.compose.resources.stringResource

/** One vesting step being edited: after how many years, and how much is yours by then. */
internal class StepDraft(
    years: String,
    percent: String,
) {
    var years by mutableStateOf(years)
    var percent by mutableStateOf(percent)

    fun toStep(): VestingStep? {
        val y = years.toIntOrNull() ?: return null
        val p = percent.toIntOrNull()?.coerceIn(0, PERCENT) ?: return null
        return VestingStep(y, p * BASIS_POINTS_PER_PERCENT)
    }

    companion object {
        fun of(step: VestingStep) = StepDraft(step.years.toString(), (step.basisPoints / BASIS_POINTS_PER_PERCENT).toString())
    }
}

@Composable
internal fun rememberStepDrafts(vesting: Vesting?): MutableList<StepDraft> =
    remember { mutableStateListOf<StepDraft>().apply { addAll(vesting?.steps.orEmpty().map(StepDraft::of)) } }

private val digits = TextFieldOptions(keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))

/** When you joined, as typed: service for vesting counts from this month. */
internal class JoinedDate(
    val year: String,
    val onYear: (String) -> Unit,
    val month: Int?,
    val onMonth: (Int?) -> Unit,
)

/** Vesting and when you joined, folded away behind an Advanced gear since most matches vest right away. */
@Composable
internal fun AdvancedMatchCard(
    steps: MutableList<StepDraft>,
    joined: JoinedDate,
) {
    val palette = tandemPalette
    var open by remember { mutableStateOf(steps.isNotEmpty()) }
    SurfaceCard {
        AdvancedMatchHeader(open) { open = !open }
        AnimatedVisibility(open) {
            Column(
                Modifier.padding(start = TandemSpacing.large, end = TandemSpacing.large, bottom = TandemSpacing.large),
                verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
            ) {
                Text(
                    stringResource(Res.string.retirement_vesting_intro),
                    color = palette.muted,
                    fontSize = TandemTypography.compactBody,
                )
                val current = Vesting(steps.mapNotNull { it.toStep() })
                FilterPills(
                    vestingPresets.mapIndexed { index, (label, _) -> index to stringResource(label) },
                    vestingPresets.indexOfFirst { it.second == current },
                    { index ->
                        steps.clear()
                        steps.addAll(
                            vestingPresets[index]
                                .second.steps
                                .map(StepDraft::of),
                        )
                    },
                )
                VestingSteps(steps)
                if (steps.isNotEmpty()) JoinedFields(joined)
            }
        }
    }
}

@Composable
private fun AdvancedMatchHeader(
    open: Boolean,
    onToggle: () -> Unit,
) {
    val palette = tandemPalette
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onToggle).padding(TandemSpacing.large),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
    ) {
        Icon(Lucide.Settings, null, Modifier.size(TandemIconSize.medium), tint = palette.muted)
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(Res.string.retirement_advanced),
                color = palette.text,
                fontSize = TandemTypography.action,
                fontWeight = FontWeight.Medium,
            )
            Text(stringResource(Res.string.retirement_vesting_schedule), color = palette.muted, fontSize = TandemTypography.compactBody)
        }
        Icon(if (open) Lucide.ChevronUp else Lucide.ChevronDown, null, Modifier.size(TandemIconSize.medium), tint = palette.muted)
    }
}

@Composable
private fun JoinedFields(joined: JoinedDate) {
    val palette = tandemPalette
    TextFieldCard(stringResource(Res.string.retirement_vesting_year_joined), joined.year, {
        joined.onYear(it.filter(Char::isDigit).take(YEAR_LENGTH))
    }, digits)
    Text(
        stringResource(Res.string.retirement_vesting_month_joined),
        color = palette.muted,
        fontSize = TandemTypography.label,
    )
    PillGrid(
        (1..MONTHS_PER_YEAR).map<Int, Pair<Int?, String>> {
            it to formatShortMonthName(it)
        },
        joined.month,
        joined.onMonth,
        columns = 4,
    )
}

/** Each step as years of service and the share that's yours, with a button to add another. */
@Composable
private fun VestingSteps(steps: MutableList<StepDraft>) {
    steps.forEachIndexed { index, step ->
        Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                TextFieldCard(
                    stringResource(Res.string.retirement_vesting_after_years),
                    step.years,
                    { step.years = it.filter(Char::isDigit).take(2) },
                    digits,
                )
            }
            Column(Modifier.weight(1f)) {
                TextFieldCard(
                    stringResource(Res.string.retirement_vesting_yours_percent),
                    step.percent,
                    { step.percent = it.filter(Char::isDigit).take(MAX_PERCENT_DIGITS) },
                    digits,
                )
            }
            TandemIconButton(Lucide.Trash2, stringResource(Res.string.retirement_vesting_remove_step)) { steps.removeAt(index) }
        }
    }
    TandemActionButton(
        stringResource(Res.string.retirement_vesting_add_step),
        TandemActionButtonTone.NEUTRAL,
        Modifier.fillMaxWidth(),
        icon = Lucide.Plus,
    ) {
        val last = steps.lastOrNull()?.toStep()
        steps.add(StepDraft(((last?.years ?: 0) + 1).toString(), PERCENT.toString()))
    }
}
