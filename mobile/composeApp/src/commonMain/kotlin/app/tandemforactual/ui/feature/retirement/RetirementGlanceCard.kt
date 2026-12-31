@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.retirement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.planning.OutlookBand
import app.tandemforactual.data.planning.RetirementProfile
import app.tandemforactual.data.planning.RetirementProgress
import app.tandemforactual.data.planning.RetirementScenario
import app.tandemforactual.data.planning.RetirementSimulations
import app.tandemforactual.data.planning.SavingWhatIf
import app.tandemforactual.ui.core.PERCENT
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.rememberBudgetFlag
import app.tandemforactual.ui.core.ui.ClosedWhenSubmitted
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.core.ui.submitting
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.ProgressRing
import app.tandemforactual.ui.design.feedback.ProgressRingStyle
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.home_set_up
import app.tandemforactual.ui.generated.resources.retirement_glance_chance
import app.tandemforactual.ui.generated.resources.retirement_glance_close
import app.tandemforactual.ui.generated.resources.retirement_glance_description
import app.tandemforactual.ui.generated.resources.retirement_glance_needs_attention
import app.tandemforactual.ui.generated.resources.retirement_glance_needs_birth_year
import app.tandemforactual.ui.generated.resources.retirement_glance_on_track
import app.tandemforactual.ui.generated.resources.retirement_glance_set_up
import app.tandemforactual.ui.generated.resources.retirement_glance_title
import app.tandemforactual.ui.generated.resources.retirement_glance_what_if
import app.tandemforactual.ui.generated.resources.retirement_outlook_edit
import app.tandemforactual.ui.generated.resources.retirement_outlook_percent
import app.tandemforactual.ui.generated.resources.retirement_outlook_running
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The ring's diameter as a multiple of the percent's font size, so the percent fits inside at any font scale. */
private const val RING_TO_TEXT = 3.4f

/** What the summary at the top of the Retirement screen shows. */
internal sealed interface GlanceView {
    data object NeedsBirthYear : GlanceView

    data object NotSetUp : GlanceView

    data object Running : GlanceView

    data class Result(
        val percent: Int,
        val targetAge: Int,
        val whatIf: SavingWhatIf?,
    ) : GlanceView
}

/** The outlook's band in words. */
internal fun outlookBandLabel(band: OutlookBand): StringResource =
    when (band) {
        OutlookBand.ON_TRACK -> Res.string.retirement_glance_on_track
        OutlookBand.CLOSE -> Res.string.retirement_glance_close
        OutlookBand.NEEDS_ATTENTION -> Res.string.retirement_glance_needs_attention
    }

/** The outlook's band as a colour, always shown alongside its words and percent. */
@Composable
internal fun outlookBandColor(band: OutlookBand): Color =
    when (band) {
        OutlookBand.ON_TRACK -> tandemPalette.positive
        OutlookBand.CLOSE -> tandemPalette.warning
        OutlookBand.NEEDS_ATTENTION -> tandemPalette.negative
    }

/**
 * Whether savings are on track, from the same simulation as the outlook card, with a what-if from two short extra runs.
 * Tapping it edits the outlook's assumptions; without a birth year it goes to retirement setup instead.
 */
@Composable
internal fun RetirementGlance(
    state: AppState,
    mobileSession: TandemMobileSession,
    liveAccounts: List<LiveAccountSummary>,
    profiles: List<RetirementProfile>,
    currentYear: Int,
    onAddBirthYear: () -> Unit,
) {
    var editing by rememberBudgetFlag(state.selectedBudgetId, "glance-outlook")
    val submit = rememberSubmitOnce()
    ClosedWhenSubmitted(state, mobileSession, "retirement-outlook") { editing = false }
    val outlook = mobileSession.planning.retirementOutlook
    val currentAge = profiles.firstNotNullOfOrNull { it.ageIn(currentYear) }
    val money = rememberOutlookMoney(state, mobileSession, liveAccounts, profiles)
    val scenario = if (outlook != null && currentAge != null) outlook.scenario(currentAge, money.savingsMinor, money.incomes) else null
    val view = rememberGlanceView(scenario, currentAge != null)
    GlanceCard(state, view) {
        if (currentAge == null) {
            onAddBirthYear()
        } else {
            editing = true
        }
    }
    if (currentAge == null) return
    RetirementOutlookSheet(
        editing,
        outlook,
        currentAge,
        mobileSession.budgetDisplaySettings,
        SaveState(!state.readOnlyMode, submit.running, state.selectedBudgetId),
        onDismiss = { editing = false },
    ) {
        submit.attempt {
            val saved =
                state.submitting("retirement-outlook") {
                    mobileSession.finishing(state.selectedBudgetId) { budget -> mobileSession.planning.saveRetirementOutlook(budget, it) }
                }
            if (saved) editing = false
        }
    }
}

/** Runs the simulation and the what-if away from the main thread, keeping the last result on screen while new ones run. */
@Composable
private fun rememberGlanceView(
    scenario: RetirementScenario?,
    hasAge: Boolean,
): GlanceView {
    var result by remember { mutableStateOf<GlanceView.Result?>(null) }
    LaunchedEffect(scenario) {
        if (scenario == null) return@LaunchedEffect
        result =
            withContext(Dispatchers.Default) {
                val percent = RetirementProgress.percent(RetirementSimulations.simulate(scenario))
                GlanceView.Result(percent, scenario.targetAge, RetirementProgress.whatIf(scenario, percent))
            }
    }
    return when {
        !hasAge -> GlanceView.NeedsBirthYear
        scenario == null -> GlanceView.NotSetUp
        else -> result ?: GlanceView.Running
    }
}

@Composable
internal fun GlanceCard(
    state: AppState,
    view: GlanceView,
    onOpen: () -> Unit,
) {
    SectionCard(
        stringResource(Res.string.retirement_glance_title),
        action = stringResource(Res.string.retirement_outlook_edit).takeIf { view is GlanceView.Result },
        onClick = onOpen,
    ) {
        SectionCardBody {
            when (view) {
                GlanceView.NeedsBirthYear -> {
                    GlanceText(stringResource(Res.string.retirement_glance_needs_birth_year))
                }

                GlanceView.NotSetUp -> {
                    GlanceText(stringResource(Res.string.retirement_glance_set_up))
                    TandemActionButton(
                        stringResource(Res.string.home_set_up),
                        TandemActionButtonTone.PRIMARY,
                        Modifier.fillMaxWidth(),
                        onClick = onOpen,
                    )
                }

                GlanceView.Running -> {
                    GlanceText(stringResource(Res.string.retirement_outlook_running))
                }

                is GlanceView.Result -> {
                    GlanceResult(state, view)
                }
            }
        }
    }
}

@Composable
private fun GlanceText(text: String) {
    Text(text, color = tandemPalette.muted, fontSize = TandemTypography.compactBody)
}

@Composable
private fun GlanceResult(
    state: AppState,
    view: GlanceView.Result,
) {
    val palette = tandemPalette
    val band = RetirementProgress.band(view.percent)
    val color = outlookBandColor(band)
    val bandText = stringResource(outlookBandLabel(band))
    val diameter = with(LocalDensity.current) { TandemTypography.sectionTitle.toDp() } * RING_TO_TEXT
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(TandemSpacing.large)) {
        ProgressRing(
            view.percent / PERCENT.toFloat(),
            color,
            stringResource(Res.string.retirement_glance_description, view.percent, view.targetAge, bandText),
            diameter,
            ProgressRingStyle(palette.raised, TandemSpacing.small, TandemMotion.CHART_REVEAL_MILLIS, revealFromZero = true),
        ) {
            Text(
                stringResource(Res.string.retirement_outlook_percent, view.percent),
                color = palette.text,
                fontSize = TandemTypography.sectionTitle,
                fontWeight = FontWeight.SemiBold,
                fontFamily = tandemAlloFamily(),
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
            Text(bandText, color = color, fontSize = TandemTypography.cardTitle, fontWeight = FontWeight.SemiBold)
            Text(
                stringResource(Res.string.retirement_glance_chance, view.targetAge),
                color = palette.muted,
                fontSize = TandemTypography.compactBody,
            )
        }
    }
    view.whatIf?.let { whatIf ->
        GlanceText(stringResource(Res.string.retirement_glance_what_if, state.maskedCurrency(whatIf.extraMonthlyMinor), whatIf.percent))
    }
}
