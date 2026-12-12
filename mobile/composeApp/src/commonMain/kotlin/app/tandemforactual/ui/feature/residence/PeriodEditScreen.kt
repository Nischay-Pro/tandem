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
import app.tandemforactual.data.planning.PeriodKind
import app.tandemforactual.data.regions.Region
import app.tandemforactual.ui.core.format.displayName
import app.tandemforactual.ui.core.format.flagCode
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.rememberSubmitOnce
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.inputs.FilterPills
import app.tandemforactual.ui.design.inputs.PillGrid
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.sheets.ConfirmedDestructiveButton
import app.tandemforactual.ui.design.sheets.DestructiveConfirmation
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
    val thisMonth = platformTodayIsoDate().take(7)
    var kind by remember(existing?.id) { mutableStateOf(existing?.kind ?: PeriodKind.RESIDENCE) }
    var region by remember(existing?.id) { mutableStateOf(existing?.region ?: Region.US) }
    var fromYear by remember(existing?.id) { mutableStateOf((existing?.from ?: thisMonth).take(4)) }
    var fromMonth by remember(existing?.id) { mutableStateOf((existing?.from ?: thisMonth).drop(5).toInt()) }
    var ongoing by remember(existing?.id) { mutableStateOf(existing?.through == null) }
    var toYear by remember(existing?.id) { mutableStateOf((existing?.through ?: thisMonth).take(4)) }
    var toMonth by remember(existing?.id) { mutableStateOf((existing?.through ?: thisMonth).drop(5).toInt()) }
    val from = monthId(fromYear, fromMonth)
    val through = if (ongoing) null else monthId(toYear, toMonth)
    val problem =
        when {
            from == null -> stringResource(Res.string.residence_problem_start_year)
            !ongoing && through == null -> stringResource(Res.string.residence_problem_end_year)
            through != null && through < from -> stringResource(Res.string.residence_problem_end_before_start)
            else -> null
        }
    val newId = remember(existing?.id) { "period-${Random.nextLong().toULong().toString(36)}" }
    val submit = rememberSubmitOnce()
    PageColumn(verticalSpacing = TandemSpacing.large) {
        SectionCard(stringResource(Res.string.residence_period)) {
            Column(Modifier.padding(TandemSpacing.large), verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
                FilterPills(PeriodKind.entries.map { it to it.displayLabel() }, kind, { kind = it })
                PillGrid(countries.map { it to it.displayName() }, region, { region = it }, columns = 2, flag = { it.flagCode })
            }
        }
        SectionCard(stringResource(Res.string.residence_dates)) {
            Column(Modifier.padding(TandemSpacing.large), verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium)) {
                MonthField(stringResource(Res.string.residence_from), fromYear, fromMonth, { fromYear = it }, { fromMonth = it })
                FilterPills(
                    listOf(
                        true to stringResource(Res.string.residence_still_there),
                        false to stringResource(Res.string.residence_ended),
                    ),
                    ongoing,
                    { ongoing = it },
                )
                if (!ongoing) MonthField(stringResource(Res.string.residence_through), toYear, toMonth, { toYear = it }, { toMonth = it })
                problem?.let { Text(it, color = tandemPalette.warning, fontSize = TandemTypography.label) }
            }
        }
        TandemActionButton(
            stringResource(Res.string.debt_terms_save),
            TandemActionButtonTone.PRIMARY,
            Modifier.fillMaxWidth(),
            enabled = problem == null && from != null && !state.readOnlyMode,
            loading = submit.running,
        ) {
            val period = JurisdictionPeriod(existing?.id ?: newId, kind, region, from!!, through)
            submit.attempt {
                val planning = mobileSession.planning
                if (planning.saveJurisdictionPeriods(state.selectedBudgetId, listOf(period))) {
                    planning.addRegion(state.selectedBudgetId, region)
                    navigation.back()
                }
            }
        }
        if (existing != null) {
            PeriodDeleteButton(enabled = !state.readOnlyMode && !submit.running) {
                submit.attempt {
                    if (mobileSession.planning.deleteJurisdictionPeriod(state.selectedBudgetId, existing.id)) navigation.back()
                }
            }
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
