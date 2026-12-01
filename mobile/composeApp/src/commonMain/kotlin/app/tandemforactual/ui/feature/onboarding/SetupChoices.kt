@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.onboarding

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.core.automation.automationIntro
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.automation_reads
import app.tandemforactual.ui.generated.resources.automation_reads_subtitle
import app.tandemforactual.ui.generated.resources.automation_title
import app.tandemforactual.ui.generated.resources.automation_writes
import app.tandemforactual.ui.generated.resources.automation_writes_subtitle
import app.tandemforactual.ui.generated.resources.setup_alerts_bills
import app.tandemforactual.ui.generated.resources.setup_alerts_bills_detail
import app.tandemforactual.ui.generated.resources.setup_alerts_detail
import app.tandemforactual.ui.generated.resources.setup_alerts_overspending
import app.tandemforactual.ui.generated.resources.setup_alerts_overspending_detail
import app.tandemforactual.ui.generated.resources.setup_alerts_title
import app.tandemforactual.ui.generated.resources.setup_alerts_uncategorized
import app.tandemforactual.ui.generated.resources.setup_alerts_uncategorized_detail
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** How setup asks for the system notification permission, which it does only when an alert is turned on. */
internal class SetupNotificationPermission(
    val granted: Boolean?,
    val request: () -> Unit,
)

private class SetupAlert(
    val title: StringResource,
    val detail: StringResource,
    val isOn: (AppState) -> Boolean,
    val turn: (AppState, Boolean) -> Unit,
)

private val setupAlerts =
    listOf(
        SetupAlert(Res.string.setup_alerts_bills, Res.string.setup_alerts_bills_detail, { it.upcomingBillAlerts }) { state, on ->
            state.upcomingBillAlerts = on
        },
        SetupAlert(
            Res.string.setup_alerts_overspending,
            Res.string.setup_alerts_overspending_detail,
            { it.overspendingAlerts },
        ) { state, on ->
            state.overspendingAlerts = on
        },
        SetupAlert(
            Res.string.setup_alerts_uncategorized,
            Res.string.setup_alerts_uncategorized_detail,
            { it.uncategorizedAlerts },
        ) { state, on ->
            state.uncategorizedAlerts = on
        },
    )

/** A few alerts worth having from the start, all off; turning one on asks for permission right then. */
@Composable
internal fun SetupAlertsSection(
    state: AppState,
    permission: SetupNotificationPermission,
) {
    SectionCard(stringResource(Res.string.setup_alerts_title), stringResource(Res.string.setup_alerts_detail)) {
        setupAlerts.forEachIndexed { index, alert ->
            if (index > 0) DividerLine()
            ToggleRow(stringResource(alert.title), stringResource(alert.detail), alert.isOn(state)) { on ->
                alert.turn(state, on)
                if (on && permission.granted != true) permission.request()
            }
        }
    }
}

/** The two automation opt-ins, both off; encrypted budgets set these up later in Settings. */
@Composable
internal fun SetupAutomationSection(state: AppState) {
    SectionCard(stringResource(Res.string.automation_title), stringResource(automationIntro())) {
        ToggleRow(
            stringResource(Res.string.automation_writes),
            stringResource(Res.string.automation_writes_subtitle),
            state.automationWritesEnabled,
        ) { state.automationWritesEnabled = it }
        DividerLine()
        ToggleRow(
            stringResource(Res.string.automation_reads),
            stringResource(Res.string.automation_reads_subtitle),
            state.automationReadsEnabled,
        ) { state.automationReadsEnabled = it }
    }
}
