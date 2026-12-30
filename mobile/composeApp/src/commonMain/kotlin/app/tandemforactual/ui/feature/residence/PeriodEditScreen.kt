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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.JurisdictionPeriod
import app.tandemforactual.data.planning.MoveMarks
import app.tandemforactual.data.planning.PeriodKind
import app.tandemforactual.data.regions.Region
import app.tandemforactual.ui.core.MONTH_START
import app.tandemforactual.ui.core.YEAR_LENGTH
import app.tandemforactual.ui.core.format.displayName
import app.tandemforactual.ui.core.format.flagCode
import app.tandemforactual.ui.core.format.numberSeparators
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.inputs.PillGrid
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.ConfirmedDestructiveButton
import app.tandemforactual.ui.design.sheets.DestructiveConfirmation
import app.tandemforactual.ui.design.templates.NumberKeypadPage
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_delete
import app.tandemforactual.ui.generated.resources.debt_terms_save
import app.tandemforactual.ui.generated.resources.residence_dates
import app.tandemforactual.ui.generated.resources.residence_ended
import app.tandemforactual.ui.generated.resources.residence_from
import app.tandemforactual.ui.generated.resources.residence_kind_lived
import app.tandemforactual.ui.generated.resources.residence_kind_tax
import app.tandemforactual.ui.generated.resources.residence_kind_worked
import app.tandemforactual.ui.generated.resources.residence_period
import app.tandemforactual.ui.generated.resources.residence_period_delete_confirm
import app.tandemforactual.ui.generated.resources.residence_period_delete_dismiss
import app.tandemforactual.ui.generated.resources.residence_period_delete_message
import app.tandemforactual.ui.generated.resources.residence_period_delete_title
import app.tandemforactual.ui.generated.resources.residence_problem_end_before_start
import app.tandemforactual.ui.generated.resources.residence_problem_end_year
import app.tandemforactual.ui.generated.resources.residence_problem_start_year
import app.tandemforactual.ui.generated.resources.residence_still_there
import app.tandemforactual.ui.generated.resources.residence_through
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import kotlin.random.Random
import org.jetbrains.compose.resources.stringResource

/** Countries a period can be in; everywhere isn't a place to live. */
internal val countries = Region.entries.filter { it != Region.GLOBAL }

/** Adds or changes one period of living, working or tax residence in a country. */
@Composable
internal fun PeriodEditScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    val existing = mobileSession.planning.jurisdictionPeriods.firstOrNull { it.id == state.selectedJurisdictionPeriodId }
    val draft = remember(existing?.id) { PeriodDraft(existing, platformTodayIsoDate().take(7)) }
    val from = draft.from
    val through = draft.through
    val problem = periodProblem(from, through, draft.ongoing)
    val newId = remember(existing?.id) { "period-${Random.nextLong().toULong().toString(36)}" }
    val submit = rememberSubmitOnce()
    NumberKeypadPage(state.budgetDisplaySettings.numberSeparators()) { keypad ->
        PageColumn(verticalSpacing = TandemSpacing.large) {
            PeriodPlaceCard(draft)
            PeriodDatesCard(draft, problem)
            TandemActionButton(
                stringResource(Res.string.debt_terms_save),
                TandemActionButtonTone.PRIMARY,
                Modifier.fillMaxWidth(),
                enabled = problem == null && from != null && !state.readOnlyMode,
                loading = submit.running,
            ) {
                if (!keypad.commit()) return@TandemActionButton
                val start = draft.from ?: return@TandemActionButton
                val period =
                    JurisdictionPeriod(
                        existing?.id ?: newId,
                        draft.kind,
                        draft.region,
                        start,
                        draft.through,
                        existing.marksKeptFor(draft, start),
                    )
                submit.attempt {
                    val planning = mobileSession.planning
                    val saved =
                        mobileSession.finishing(state.selectedBudgetId) { budget ->
                            planning.saveJurisdictionPeriods(budget, listOf(period)).also {
                                if (it) planning.addRegion(budget, period.region)
                            }
                        }
                    if (saved) navigation.back()
                }
            }
            if (existing != null) {
                PeriodDeleteButton(enabled = !state.readOnlyMode && !submit.running) {
                    submit.attempt {
                        if (mobileSession.finishing(state.selectedBudgetId) { budget ->
                                mobileSession.planning.deleteJurisdictionPeriod(
                                    budget,
                                    existing.id,
                                )
                            }
                        ) {
                            navigation.back()
                        }
                    }
                }
            }
        }
    }
}

/** The saved move's marks when the save changes nothing about it, otherwise none. */
private fun JurisdictionPeriod?.marksKeptFor(
    draft: PeriodDraft,
    start: String,
): MoveMarks {
    val unchanged = this != null && kind == draft.kind && region == draft.region && from == start && through == draft.through
    return if (unchanged) marks else MoveMarks()
}

private class PeriodDraft(
    existing: JurisdictionPeriod?,
    thisMonth: String,
) {
    var kind by mutableStateOf(existing?.kind ?: PeriodKind.RESIDENCE)
    var region by mutableStateOf(existing?.region ?: Region.US)
    var fromYear by mutableStateOf((existing?.from ?: thisMonth).take(YEAR_LENGTH))
    var fromMonth by mutableStateOf((existing?.from ?: thisMonth).drop(MONTH_START).toInt())
    var ongoing by mutableStateOf(existing?.through == null)
    var toYear by mutableStateOf((existing?.through ?: thisMonth).take(YEAR_LENGTH))
    var toMonth by mutableStateOf((existing?.through ?: thisMonth).drop(MONTH_START).toInt())
    val from: String? get() = monthId(fromYear, fromMonth)
    val through: String? get() = if (ongoing) null else monthId(toYear, toMonth)
}

@Composable
private fun periodProblem(
    from: String?,
    through: String?,
    ongoing: Boolean,
): String? =
    when {
        from == null -> stringResource(Res.string.residence_problem_start_year)
        !ongoing && through == null -> stringResource(Res.string.residence_problem_end_year)
        through != null && through < from -> stringResource(Res.string.residence_problem_end_before_start)
        else -> null
    }

@Composable
private fun PeriodPlaceCard(draft: PeriodDraft) {
    SectionCard(stringResource(Res.string.residence_period)) {
        Column(Modifier.padding(TandemSpacing.large), verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
            WrappingFilterPills(PeriodKind.entries.map { it to it.displayLabel() }, draft.kind, { draft.kind = it })
            PillGrid(countries.map { it to it.displayName() }, draft.region, { draft.region = it }, columns = 2, flag = { it.flagCode })
        }
    }
}

@Composable
private fun PeriodDatesCard(
    draft: PeriodDraft,
    problem: String?,
) {
    SectionCard(stringResource(Res.string.residence_dates)) {
        Column(Modifier.padding(TandemSpacing.large), verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
            MonthField(
                "period.from",
                stringResource(Res.string.residence_from),
                draft.fromYear,
                draft.fromMonth,
                onYear = { draft.fromYear = it },
                onMonth = { draft.fromMonth = it },
            )
            WrappingFilterPills(
                listOf(
                    true to stringResource(Res.string.residence_still_there),
                    false to stringResource(Res.string.residence_ended),
                ),
                draft.ongoing,
                { draft.ongoing = it },
            )
            if (!draft.ongoing) {
                MonthField(
                    "period.through",
                    stringResource(Res.string.residence_through),
                    draft.toYear,
                    draft.toMonth,
                    onYear = { draft.toYear = it },
                    onMonth = { draft.toMonth = it },
                )
            }
            problem?.let { Text(it, color = tandemPalette.warning, fontSize = TandemTypography.label) }
        }
    }
}

@Composable
internal fun PeriodKind.displayLabel(): String =
    stringResource(
        when (this) {
            PeriodKind.RESIDENCE -> Res.string.residence_kind_lived
            PeriodKind.EMPLOYMENT -> Res.string.residence_kind_worked
            PeriodKind.TAX_RESIDENCE -> Res.string.residence_kind_tax
        },
    )

@Composable
private fun PeriodDeleteButton(
    enabled: Boolean,
    onDelete: () -> Unit,
) {
    ConfirmedDestructiveButton(
        stringResource(Res.string.budget_delete),
        DestructiveConfirmation(
            stringResource(Res.string.residence_period_delete_title),
            stringResource(Res.string.residence_period_delete_message),
            stringResource(Res.string.residence_period_delete_confirm),
            stringResource(Res.string.residence_period_delete_dismiss),
        ),
        Modifier.fillMaxWidth(),
        icon = Lucide.Trash2,
        enabled = enabled,
        onConfirm = onDelete,
    )
}
