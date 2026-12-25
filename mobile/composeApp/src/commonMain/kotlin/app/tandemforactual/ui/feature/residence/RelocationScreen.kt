@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.residence

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.JurisdictionPeriod
import app.tandemforactual.data.planning.JurisdictionTimeline
import app.tandemforactual.data.planning.PeriodKind
import app.tandemforactual.data.planning.RelocationStep
import app.tandemforactual.data.regions.Region
import app.tandemforactual.ui.core.MONTH_START
import app.tandemforactual.ui.core.YEAR_LENGTH
import app.tandemforactual.ui.core.format.displayName
import app.tandemforactual.ui.core.format.flagCode
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.CoveragePlanning
import app.tandemforactual.ui.core.session.planning.deletePlanningWithUndo
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.inputs.PillGrid
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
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
import app.tandemforactual.ui.generated.resources.residence_move_change
import app.tandemforactual.ui.generated.resources.residence_move_from
import app.tandemforactual.ui.generated.resources.residence_move_remove
import app.tandemforactual.ui.generated.resources.residence_move_remove_failed
import app.tandemforactual.ui.generated.resources.residence_move_removed
import app.tandemforactual.ui.generated.resources.residence_move_saved
import app.tandemforactual.ui.generated.resources.residence_move_saved_title
import app.tandemforactual.ui.generated.resources.residence_move_starting
import app.tandemforactual.ui.generated.resources.residence_save_move
import app.tandemforactual.ui.generated.resources.residence_the_move
import app.tandemforactual.ui.generated.resources.session_save_saved
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plane
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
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
    val progress = remember { MoveProgress() }
    val from = if (progress.saved) progress.movedFrom else current.firstOrNull()
    val thisMonth = platformTodayIsoDate().take(7)
    val planned = JurisdictionTimeline.plannedMove(planning.jurisdictionPeriods, thisMonth)
    var to by rememberSaveable { mutableStateOf(countries.first { it != from }.name) }
    var year by rememberSaveable { mutableStateOf(thisMonth.take(4)) }
    var month by rememberSaveable { mutableStateOf(thisMonth.drop(5).toInt()) }
    var newJob by rememberSaveable { mutableStateOf(true) }
    val destination = Region.valueOf(to)
    val moveMonth = monthId(year, month)
    val steps = JurisdictionTimeline.review(from, destination, planning.retirementProfiles.map { it.planId }.toSet())
    NumberKeypadPage(state.budgetDisplaySettings.numberSeparators()) { keypad ->
        PageColumn(verticalSpacing = TandemSpacing.large) {
            MoveStatus(progress.saved, destination, planned, state, mobileSession) { region, start, hadNewJob ->
                to = region.name
                year = start.take(YEAR_LENGTH)
                month = start.substring(MONTH_START).toInt()
                newJob = hadNewJob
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
                stringResource(if (progress.saved) Res.string.session_save_saved else Res.string.residence_save_move),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                enabled = moveMonth != null && !progress.saved && !state.readOnlyMode,
                loading = progress.saving,
            ) {
                if (!keypad.commit()) return@TandemActionButton
                val startMonth = monthId(year, month) ?: return@TandemActionButton
                progress.save(
                    mobileSession.sessionScope,
                    from,
                ) { saveMove(planning, state.selectedBudgetId, destination, startMonth, newJob, planned) }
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

/** Where a move taken on this page stands: running, saved, and the country it left. */
private class MoveProgress {
    var saved by mutableStateOf(false)
    var saving by mutableStateOf(false)
    var movedFrom by mutableStateOf<Region?>(null)

    fun save(
        scope: CoroutineScope,
        from: Region?,
        action: suspend () -> Boolean,
    ) {
        if (saving || saved) return
        saving = true
        movedFrom = from
        scope.launch {
            try {
                saved = action()
            } finally {
                saving = false
            }
        }
    }
}

/** Confirms a move saved here, or lists the one saved for a later month. */
@Composable
private fun MoveStatus(
    saved: Boolean,
    destination: Region,
    planned: JurisdictionPeriod?,
    state: AppState,
    mobileSession: TandemMobileSession,
    onChange: (Region, String, Boolean) -> Unit,
) {
    if (saved) {
        InlineMessage(stringResource(Res.string.residence_move_saved, destination.displayName()), InlineMessageKind.SUCCESS)
    } else if (planned != null) {
        PlannedMoveCard(planned, state, mobileSession, onChange)
    }
}

/**
 * The move saved for a later month, with Change to fill the form from it and Remove to take it back. Removing runs in the
 * session: the card leaves the page with the move's first period, and the periods it ended must still be reopened.
 */
@Composable
private fun PlannedMoveCard(
    planned: JurisdictionPeriod,
    state: AppState,
    mobileSession: TandemMobileSession,
    onChange: (Region, String, Boolean) -> Unit,
) {
    val planning = mobileSession.planning
    val regionName = planned.region.displayName()
    val withJob = JurisdictionTimeline.addedByMove(planning.jurisdictionPeriods, planned).any { it.kind == PeriodKind.EMPLOYMENT }
    SectionCard(stringResource(Res.string.residence_move_saved_title)) {
        ListRow(
            title = planned.region.displayName(),
            subtitle = spanText(planned),
            leading = RowLeading.Flag(planned.region.flagCode, Lucide.Plane),
        )
        if (!state.readOnlyMode) {
            Row(Modifier.padding(TandemSpacing.large), horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
                TandemActionButton(
                    stringResource(Res.string.residence_move_change),
                    TandemActionButtonTone.NEUTRAL,
                    Modifier.weight(1f),
                ) { onChange(planned.region, planned.from, withJob) }
                TandemActionButton(
                    stringResource(Res.string.residence_move_remove),
                    TandemActionButtonTone.NEUTRAL,
                    Modifier.weight(1f),
                ) { mobileSession.sessionScope.launch { removeMove(mobileSession, state.selectedBudgetId, planned, regionName) } }
            }
        }
    }
}

private suspend fun removeMove(
    mobileSession: TandemMobileSession,
    budgetId: String,
    planned: JurisdictionPeriod,
    regionName: String,
) {
    val planning = mobileSession.planning
    val before = planning.jurisdictionPeriods
    val kept = JurisdictionTimeline.withoutMove(before, planned)
    val touched = before.filter { it !in kept }
    mobileSession.deletePlanningWithUndo(
        budgetId,
        uiText(Res.string.residence_move_removed, regionName),
        failure = uiText(Res.string.residence_move_remove_failed),
        delete = { takeBack(planning, budgetId, planned) },
        restore = { planning.saveJurisdictionPeriods(budgetId, touched) },
    )
}

private suspend fun takeBack(
    planning: CoveragePlanning,
    budgetId: String,
    planned: JurisdictionPeriod,
): Boolean {
    val periods = planning.jurisdictionPeriods
    val remaining = JurisdictionTimeline.withoutMove(periods, planned)
    val added = JurisdictionTimeline.addedByMove(periods, planned)
    val deleted = ArrayList<JurisdictionPeriod>()
    val done =
        added.all { period -> planning.deleteJurisdictionPeriod(budgetId, period.id).also { if (it) deleted += period } } &&
            planning.saveJurisdictionPeriods(budgetId, remaining.filter { it !in periods })
    if (!done) planning.saveJurisdictionPeriods(budgetId, deleted)
    return done
}

private const val KEY_RADIX = 36

private fun newKey() = "period-${Random.nextLong().toULong().toString(KEY_RADIX)}"

private suspend fun saveMove(
    planning: CoveragePlanning,
    budgetId: String,
    destination: Region,
    moveMonth: String,
    newJob: Boolean,
    planned: JurisdictionPeriod?,
): Boolean {
    val before = planned?.let { JurisdictionTimeline.withoutMove(planning.jurisdictionPeriods, it) } ?: planning.jurisdictionPeriods
    if (planned != null && !takeBack(planning, budgetId, planned)) return false
    val changes =
        JurisdictionTimeline.move(before, destination, moveMonth, newJob, newKey()) { newKey() }
    if (!planning.saveJurisdictionPeriods(budgetId, changes)) return false
    planning.addRegion(budgetId, destination)
    return true
}
