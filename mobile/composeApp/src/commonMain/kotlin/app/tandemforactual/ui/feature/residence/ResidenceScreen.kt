@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.residence

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.JurisdictionPeriod
import app.tandemforactual.data.planning.JurisdictionTimeline
import app.tandemforactual.data.planning.PeriodKind
import app.tandemforactual.ui.core.format.displayName
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.Badge
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.planning_goals_now
import app.tandemforactual.ui.generated.resources.residence_add_period
import app.tandemforactual.ui.generated.resources.residence_empty_detail
import app.tandemforactual.ui.generated.resources.residence_empty_title
import app.tandemforactual.ui.generated.resources.residence_moving
import app.tandemforactual.ui.generated.resources.residence_overlap_lived
import app.tandemforactual.ui.generated.resources.residence_overlap_tax
import app.tandemforactual.ui.generated.resources.residence_overlap_worked
import app.tandemforactual.ui.generated.resources.residence_section_lived
import app.tandemforactual.ui.generated.resources.residence_section_tax
import app.tandemforactual.ui.generated.resources.residence_section_tax_detail
import app.tandemforactual.ui.generated.resources.residence_section_worked
import app.tandemforactual.ui.generated.resources.residence_section_worked_detail
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plane
import com.composables.icons.lucide.Plus
import org.jetbrains.compose.resources.stringResource

/**
 * Where you've lived, worked and been a tax resident, each with its own dates. Plans keep the country they belong to, so
 * moving never rewrites their history.
 */
@Composable
internal fun ResidenceScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    val periods = mobileSession.planning.jurisdictionPeriods
    PageColumn(verticalSpacing = TandemSpacing.large) {
        if (periods.isEmpty()) {
            SurfaceCard {
                EmptyState(
                    stringResource(Res.string.residence_empty_title),
                    stringResource(Res.string.residence_empty_detail),
                    Modifier.fillMaxWidth().padding(TandemSpacing.large),
                )
            }
        }
        JurisdictionTimeline.overlaps(periods).forEach { (first, second) -> OverlapMessage(first, second) }
        PeriodKind.entries.forEach { kind ->
            val ofKind = periods.filter { it.kind == kind }.sortedByDescending { it.from }
            if (ofKind.isNotEmpty()) {
                SectionCard(sectionTitle(kind), sectionDetail(kind)) {
                    ofKind.forEachIndexed { index, period ->
                        if (index > 0) DividerLine()
                        ListRow(
                            title = period.region.displayName(),
                            subtitle = spanText(period),
                            leading = RowLeading.None,
                            trailingContent =
                                if (period.isCurrent) {
                                    { Badge(stringResource(Res.string.planning_goals_now), tandemPalette.positive) }
                                } else {
                                    null
                                },
                            onClick = {
                                state.selectedJurisdictionPeriodId = period.id
                                navigation.open(AppRoute.RESIDENCE_PERIOD)
                            },
                        )
                    }
                }
            }
        }
        TandemActionButton(
            stringResource(Res.string.residence_moving),
            TandemActionButtonTone.PRIMARY,
            Modifier.fillMaxWidth(),
            icon = Lucide.Plane,
        ) {
            navigation.open(AppRoute.RELOCATION)
        }
        TandemActionButton(
            stringResource(Res.string.residence_add_period),
            TandemActionButtonTone.NEUTRAL,
            Modifier.fillMaxWidth(),
            icon = Lucide.Plus,
        ) {
            state.selectedJurisdictionPeriodId = ""
            navigation.open(AppRoute.RESIDENCE_PERIOD)
        }
    }
}

@Composable
private fun OverlapMessage(
    first: JurisdictionPeriod,
    second: JurisdictionPeriod,
) {
    InlineMessage(
        stringResource(
            when (first.kind) {
                PeriodKind.TAX_RESIDENCE -> Res.string.residence_overlap_tax
                PeriodKind.RESIDENCE -> Res.string.residence_overlap_lived
                PeriodKind.EMPLOYMENT -> Res.string.residence_overlap_worked
            },
            first.region.displayName(),
            second.region.displayName(),
        ),
        if (first.kind == PeriodKind.EMPLOYMENT) InlineMessageKind.INFO else InlineMessageKind.WARNING,
    )
}

@Composable
private fun sectionTitle(kind: PeriodKind) =
    stringResource(
        when (kind) {
            PeriodKind.RESIDENCE -> Res.string.residence_section_lived
            PeriodKind.EMPLOYMENT -> Res.string.residence_section_worked
            PeriodKind.TAX_RESIDENCE -> Res.string.residence_section_tax
        },
    )

@Composable
private fun sectionDetail(kind: PeriodKind) =
    when (kind) {
        PeriodKind.RESIDENCE -> null
        PeriodKind.EMPLOYMENT -> stringResource(Res.string.residence_section_worked_detail)
        PeriodKind.TAX_RESIDENCE -> stringResource(Res.string.residence_section_tax_detail)
    }
