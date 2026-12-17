@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.runtime.Composable
import app.tandemforactual.data.store.ExperimentalCardFeature
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_dashboard_experimental_off
import app.tandemforactual.ui.generated.resources.reports_experimental_balance_forecast
import app.tandemforactual.ui.generated.resources.reports_experimental_budget_analysis
import app.tandemforactual.ui.generated.resources.reports_experimental_formula
import app.tandemforactual.ui.generated.resources.reports_experimental_monte_carlo
import app.tandemforactual.ui.generated.resources.reports_experimental_sankey
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** In place of a card Actual leaves empty while [feature] is off: which setting in Actual turns it on. */
@Composable
internal fun ExperimentalCardNotice(
    title: String,
    feature: ExperimentalCardFeature,
) {
    SectionCard(title) {
        SectionCardBody {
            InlineMessage(
                stringResource(Res.string.reports_dashboard_experimental_off, stringResource(experimentalSetting(feature))),
                InlineMessageKind.INFO,
            )
        }
    }
}

/** The feature's name as Actual's experimental settings list it. */
internal fun experimentalSetting(feature: ExperimentalCardFeature): StringResource =
    when (feature) {
        ExperimentalCardFeature.BUDGET_ANALYSIS -> Res.string.reports_experimental_budget_analysis
        ExperimentalCardFeature.BALANCE_FORECAST -> Res.string.reports_experimental_balance_forecast
        ExperimentalCardFeature.FORMULA -> Res.string.reports_experimental_formula
        ExperimentalCardFeature.SANKEY -> Res.string.reports_experimental_sankey
        ExperimentalCardFeature.MONTE_CARLO -> Res.string.reports_experimental_monte_carlo
    }
