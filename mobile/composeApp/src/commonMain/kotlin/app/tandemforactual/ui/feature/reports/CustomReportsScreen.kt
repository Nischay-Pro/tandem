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
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.incomeCategoryIds
import app.tandemforactual.ui.core.state.maskedCurrency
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
import app.tandemforactual.ui.generated.resources.reports_new_report
import com.composables.icons.lucide.ChartBar
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Plus
import org.jetbrains.compose.resources.stringResource

/** Every report the person has built and saved, with a way to start a new one. */
@Composable
internal fun CustomReportsScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
) {
    val reports = mobileSession.planning.customReports
    val transactions = rememberBudgetTransactions(state, mobileSession)
    val income = remember(mobileSession.categoryRecords, mobileSession.categoryGroupRecords) { mobileSession.incomeCategoryIds() }
    val today = platformTodayIsoDate()
    val monthStart = state.monthStart
    val totals =
        remember(reports, transactions, income, today, monthStart) {
            transactions?.let { list -> reports.associate { it.id to runInPeriods(it, list, income, today, monthStart).totalMinor } }
        }

    fun open(id: String) {
        state.selectedCustomReportId = id
        state.selectedCustomReportName = reports.firstOrNull { it.id == id }?.name.orEmpty()
        navigation.open(AppRoute.CUSTOM_REPORT)
    }
    PageColumn(verticalSpacing = TandemSpacing.large) {
        if (reports.isEmpty()) {
            EmptyStateCard(
                "Build your own report",
                "Pick a period, group by category, payee or account, and filter down to what you want to see. Save it to come back later.",
                actionLabel = stringResource(Res.string.reports_new_report),
                onAction = { open("") },
            )
            return@PageColumn
        }
        TandemActionButton("New report", TandemActionButtonTone.PRIMARY, Modifier.fillMaxWidth(), icon = Lucide.Plus) { open("") }
        SectionCard("Saved reports", "${reports.size} saved") {
            reports.forEachIndexed { index, report ->
                if (index > 0) DividerLine()
                ListRow(
                    report.name,
                    report.summary(),
                    totals?.get(report.id)?.let(state::maskedCurrency),
                    leading = RowLeading.Icon(Lucide.ChartBar),
                    onClick = { open(report.id) },
                )
            }
        }
    }
}
