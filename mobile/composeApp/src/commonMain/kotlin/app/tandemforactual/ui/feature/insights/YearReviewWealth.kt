@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SectionCardBody
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_brokerage
import app.tandemforactual.ui.generated.resources.insights_year_review_crypto_accounts
import app.tandemforactual.ui.generated.resources.insights_year_review_debt_accounts
import app.tandemforactual.ui.generated.resources.insights_year_review_investment_history_note
import app.tandemforactual.ui.generated.resources.insights_year_review_net_worth
import app.tandemforactual.ui.generated.resources.insights_year_review_net_worth_fell
import app.tandemforactual.ui.generated.resources.insights_year_review_net_worth_rose
import app.tandemforactual.ui.generated.resources.insights_year_review_net_worth_steady
import app.tandemforactual.ui.generated.resources.insights_year_review_retirement_accounts
import app.tandemforactual.ui.generated.resources.insights_year_review_wealth_accounts
import kotlin.math.abs
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun YearReviewAccountClasses(
    state: AppState,
    report: YearReviewFigures,
) {
    val changes = report.accountClassChanges.filter { it.accountClass != AccountClass.EVERYDAY }
    if (changes.isEmpty()) return
    SectionCard(stringResource(Res.string.insights_year_review_wealth_accounts)) {
        changes.forEachIndexed { index, change ->
            if (index > 0) DividerLine()
            val label =
                when (change.accountClass) {
                    AccountClass.EVERYDAY -> null
                    AccountClass.INVESTMENT -> Res.string.insights_year_review_brokerage
                    AccountClass.RETIREMENT -> Res.string.insights_year_review_retirement_accounts
                    AccountClass.CRYPTO -> Res.string.insights_year_review_crypto_accounts
                    AccountClass.DEBT -> Res.string.insights_year_review_debt_accounts
                } ?: return@forEachIndexed
            Row(
                Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.small),
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(label), modifier = Modifier.weight(1f), color = tandemPalette.text, fontSize = TandemTypography.body)
                Text(
                    state.maskedCurrency(change.changeMinor),
                    color = tandemPalette.text,
                    fontSize = TandemTypography.compactBody,
                    style = tabularTextStyle,
                )
            }
        }
        DividerLine()
        SectionCardBody {
            Text(
                stringResource(Res.string.insights_year_review_investment_history_note),
                color = tandemPalette.muted,
                fontSize = TandemTypography.compactBody,
            )
        }
    }
}

@Composable
internal fun YearReviewNetWorth(
    state: AppState,
    report: YearReviewFigures,
) {
    val change = report.netWorthChangeMinor ?: return
    val message =
        when {
            change > 0L -> stringResource(Res.string.insights_year_review_net_worth_rose, state.maskedCurrency(change), report.year)
            change < 0L -> stringResource(Res.string.insights_year_review_net_worth_fell, state.maskedCurrency(abs(change)), report.year)
            else -> stringResource(Res.string.insights_year_review_net_worth_steady)
        }
    SectionCard(stringResource(Res.string.insights_year_review_net_worth)) {
        SectionCardBody {
            Text(
                message,
                color = if (change < 0L) tandemPalette.negative else tandemPalette.positive,
                fontSize = TandemTypography.body,
                style = tabularTextStyle,
            )
        }
    }
}
