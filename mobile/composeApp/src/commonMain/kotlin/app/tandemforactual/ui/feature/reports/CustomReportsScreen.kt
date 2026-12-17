@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.tandemforactual.data.actual.ActualRelease
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.rememberAppCounting
import app.tandemforactual.ui.core.state.rememberBudgetTransactions
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_custom_empty_message
import app.tandemforactual.ui.generated.resources.reports_custom_empty_title
import app.tandemforactual.ui.generated.resources.reports_new_report
import app.tandemforactual.ui.generated.resources.reports_saved_count
import app.tandemforactual.ui.generated.resources.reports_saved_reports
import com.composables.icons.lucide.ChartBar
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Every report the person has built and saved, with a way to start a new one. */
@Composable
internal fun CustomReportsScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    val reports = mobileSession.planning.customReports
    val records = rememberBudgetTransactions(state, mobileSession)
    val counting = rememberAppCounting(state, mobileSession)
    val today = platformTodayIsoDate()
    val release = ActualRelease.of(mobileSession.serverVersions?.actual)
    val totals =
        remember(reports, records, counting, today, release) {
            if (records == null || counting == null) {
                null
            } else {
                reports.associate { it.id to runInPeriods(it, records, counting, today, release).totalMinor }
            }
        }

    fun open(id: String) {
        state.selectedCustomReportId = id
        state.selectedCustomReportName = reports.firstOrNull { it.id == id }?.name.orEmpty()
        navigation.open(AppRoute.CUSTOM_REPORT)
    }
    PageColumn(verticalSpacing = TandemSpacing.large) {
        if (reports.isEmpty()) {
            EmptyStateCard(
                stringResource(Res.string.reports_custom_empty_title),
                stringResource(Res.string.reports_custom_empty_message),
                actionLabel = stringResource(Res.string.reports_new_report),
                onAction = { open("") },
            )
            return@PageColumn
        }
        TandemActionButton(
            stringResource(Res.string.reports_new_report),
            TandemActionButtonTone.PRIMARY,
            Modifier.fillMaxWidth(),
            icon = Lucide.Plus,
        ) { open("") }
        SectionCard(
            stringResource(Res.string.reports_saved_reports),
            pluralStringResource(Res.plurals.reports_saved_count, reports.size, reports.size),
        ) {
            reports.forEachIndexed { index, report ->
                if (index > 0) DividerLine()
                ListRow(
                    report.name,
                    report.summary().map { it.resolve() }.joinToString(" · "),
                    totals?.get(report.id)?.let(state::maskedCurrency),
                    leading = RowLeading.Icon(Lucide.ChartBar),
                    onClick = { open(report.id) },
                )
            }
        }
    }
}
