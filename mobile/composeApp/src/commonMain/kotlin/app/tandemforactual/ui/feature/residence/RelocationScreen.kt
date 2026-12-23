@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.residence

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.JurisdictionTimeline
import app.tandemforactual.data.planning.PeriodKind
import app.tandemforactual.data.planning.RelocationStep
import app.tandemforactual.data.regions.Region
import app.tandemforactual.ui.core.format.displayName
import app.tandemforactual.ui.core.format.flagCode
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.CoveragePlanning
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.PillGrid
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.NumberKeypadPage
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.relocation_moving_to
import app.tandemforactual.ui.generated.resources.relocation_new_job
import app.tandemforactual.ui.generated.resources.relocation_new_job_no
import app.tandemforactual.ui.generated.resources.relocation_new_job_yes
import app.tandemforactual.ui.generated.resources.relocation_tax_note
import app.tandemforactual.ui.generated.resources.residence_move_add_current
import app.tandemforactual.ui.generated.resources.residence_move_from
import app.tandemforactual.ui.generated.resources.residence_move_saved
import app.tandemforactual.ui.generated.resources.residence_move_starting
import app.tandemforactual.ui.generated.resources.residence_save_move
import app.tandemforactual.ui.generated.resources.residence_the_move
import app.tandemforactual.ui.generated.resources.session_save_saved
import kotlin.random.Random
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
private fun moveDetail(from: Region?): String =
    from?.let { stringResource(Res.string.residence_move_from, it.displayName()) } ?: stringResource(Res.string.residence_move_add_current)

@Composable
private fun NewJobChoice(
    newJob: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Text(stringResource(Res.string.relocation_new_job), color = tandemPalette.muted, fontSize = TandemTypography.label)
    WrappingFilterPills(
        listOf(
            true to stringResource(Res.string.relocation_new_job_yes),
            false to stringResource(Res.string.relocation_new_job_no),
        ),
        newJob,
        onChange,
    )
}

/**
 * Records a move to another country and lists what to look at: plans you hold there and here, plans you could add, the
 * split tax year and the new currency. Old plans and their history stay as they are.
 */
@Composable
internal fun RelocationScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    val planning = mobileSession.planning
    val current = JurisdictionTimeline.regionsIn(planning.jurisdictionPeriods, PeriodKind.RESIDENCE, platformTodayIsoDate().take(7))
    var movedFrom by remember { mutableStateOf<Region?>(null) }
    var saved by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val from = if (saved) movedFrom else current.firstOrNull()
    val thisMonth = platformTodayIsoDate().take(7)
    var to by rememberSaveable { mutableStateOf(countries.first { it != from }.name) }
    var year by rememberSaveable { mutableStateOf(thisMonth.take(4)) }
    var month by rememberSaveable { mutableStateOf(thisMonth.drop(5).toInt()) }
    var newJob by rememberSaveable { mutableStateOf(true) }
    val destination = Region.valueOf(to)
    val moveMonth = monthId(year, month)
    val steps = JurisdictionTimeline.review(from, destination, planning.retirementProfiles.map { it.planId }.toSet())
    val scope = rememberCoroutineScope()
    NumberKeypadPage(state.budgetDisplaySettings.numberSeparators()) { keypad ->
        PageColumn(verticalSpacing = TandemSpacing.large) {
            if (saved) {
                InlineMessage(stringResource(Res.string.residence_move_saved, destination.displayName()), InlineMessageKind.SUCCESS)
            }
            SectionCard(stringResource(Res.string.residence_the_move), moveDetail(from)) {
                Column(Modifier.padding(TandemSpacing.large), verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
                    Text(stringResource(Res.string.relocation_moving_to), color = tandemPalette.muted, fontSize = TandemTypography.label)
                    DestinationPills(from, to) { to = it }
                    MonthField("move.start", stringResource(Res.string.residence_move_starting), year, month, { year = it }, { month = it })
                    NewJobChoice(newJob) { newJob = it }
                }
            }
            RelocationChecklist(steps, destination) { step ->
                when (step) {
                    is RelocationStep.ConsiderPlan -> navigation.open(AppRoute.RETIREMENT_SETUP)
                    is RelocationStep.NewCurrency -> navigation.open(AppRoute.EXCHANGE_RATES)
                    else -> Unit
                }
            }
            TandemActionButton(
                stringResource(if (saved) Res.string.session_save_saved else Res.string.residence_save_move),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                enabled = moveMonth != null && !saved && !state.readOnlyMode,
                loading = saving,
            ) {
                if (saving || saved || !keypad.commit()) return@TandemActionButton
                val startMonth = monthId(year, month) ?: return@TandemActionButton
                saving = true
                movedFrom = from
                scope.launch {
                    try {
                        saved = saveMove(planning, state.selectedBudgetId, destination, startMonth, newJob)
                    } finally {
                        saving = false
                    }
                }
            }
            InlineMessage(stringResource(Res.string.relocation_tax_note), InlineMessageKind.INFO)
        }
    }
}

@Composable
private fun DestinationPills(
    from: Region?,
    to: String,
    onTo: (String) -> Unit,
) {
    PillGrid(
        countries.filter { it != from }.map { it.name to it.displayName() },
        to,
        onTo,
        columns = 2,
        flag = { name -> Region.valueOf(name).flagCode },
    )
}

private suspend fun saveMove(
    planning: CoveragePlanning,
    budgetId: String,
    destination: Region,
    moveMonth: String,
    newJob: Boolean,
): Boolean {
    val changes =
        JurisdictionTimeline.move(planning.jurisdictionPeriods, destination, moveMonth, newJob) {
            "period-${Random.nextLong().toULong().toString(36)}"
        }
    if (!planning.saveJurisdictionPeriods(budgetId, changes)) return false
    planning.addRegion(budgetId, destination)
    return true
}
