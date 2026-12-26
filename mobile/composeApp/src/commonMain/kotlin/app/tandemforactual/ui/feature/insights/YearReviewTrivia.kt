@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.RadioButton
import androidx.compose.material.RadioButtonDefaults
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_trivia_debt
import app.tandemforactual.ui.generated.resources.insights_year_review_trivia_debt_empty
import app.tandemforactual.ui.generated.resources.insights_year_review_trivia_debt_fact
import app.tandemforactual.ui.generated.resources.insights_year_review_trivia_optimizer
import app.tandemforactual.ui.generated.resources.insights_year_review_trivia_optimizer_empty
import app.tandemforactual.ui.generated.resources.insights_year_review_trivia_optimizer_fact
import app.tandemforactual.ui.generated.resources.insights_year_review_trivia_prompt
import app.tandemforactual.ui.generated.resources.insights_year_review_trivia_wealth
import app.tandemforactual.ui.generated.resources.insights_year_review_trivia_wealth_empty
import app.tandemforactual.ui.generated.resources.insights_year_review_trivia_wealth_fact
import app.tandemforactual.ui.generated.resources.planning_debt_months
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private enum class YearReviewLens {
    DEBT,
    WEALTH,
    OPTIMIZER,
}

@Composable
internal fun YearReviewTrivia(
    report: YearReviewFigures,
    snapshot: YearReviewTandemSnapshot,
) {
    var selectedLens by remember(report.year) { mutableStateOf<YearReviewLens?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.large)) {
        Text(
            stringResource(Res.string.insights_year_review_trivia_prompt),
            color = tandemPalette.muted,
            fontSize = TandemTypography.body,
        )
        Column(
            Modifier.fillMaxWidth().selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
        ) {
            YearReviewLensChoice(
                YearReviewLens.DEBT,
                stringResource(Res.string.insights_year_review_trivia_debt),
                selectedLens,
            ) { selectedLens = it }
            YearReviewLensChoice(
                YearReviewLens.WEALTH,
                stringResource(Res.string.insights_year_review_trivia_wealth),
                selectedLens,
            ) { selectedLens = it }
            YearReviewLensChoice(
                YearReviewLens.OPTIMIZER,
                stringResource(Res.string.insights_year_review_trivia_optimizer),
                selectedLens,
            ) { selectedLens = it }
        }
        Column(
            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
        ) {
            when (selectedLens) {
                YearReviewLens.DEBT -> {
                    if (snapshot.debtAccounts > 0) {
                        Text(
                            stringResource(Res.string.insights_year_review_trivia_debt_fact, snapshot.debtAccounts),
                            color = tandemPalette.text,
                            fontSize = TandemTypography.sectionTitle,
                            fontWeight = FontWeight.Medium,
                        )
                        snapshot.payoffMonths?.let { months ->
                            Text(
                                pluralStringResource(Res.plurals.planning_debt_months, months, months),
                                color = tandemPalette.muted,
                                fontSize = TandemTypography.body,
                            )
                        }
                    } else {
                        Text(
                            stringResource(Res.string.insights_year_review_trivia_debt_empty),
                            color = tandemPalette.muted,
                            fontSize = TandemTypography.body,
                        )
                    }
                }

                YearReviewLens.WEALTH -> {
                    if (snapshot.investmentHoldings + snapshot.cryptoHoldings > 0) {
                        Text(
                            stringResource(
                                Res.string.insights_year_review_trivia_wealth_fact,
                                snapshot.investmentHoldings,
                                snapshot.cryptoHoldings,
                            ),
                            color = tandemPalette.text,
                            fontSize = TandemTypography.sectionTitle,
                            fontWeight = FontWeight.Medium,
                        )
                    } else {
                        Text(
                            stringResource(Res.string.insights_year_review_trivia_wealth_empty),
                            color = tandemPalette.muted,
                            fontSize = TandemTypography.body,
                        )
                    }
                }

                YearReviewLens.OPTIMIZER -> {
                    val fact =
                        if (report.purchaseCount > 0) {
                            stringResource(Res.string.insights_year_review_trivia_optimizer_fact, report.purchaseCount)
                        } else {
                            stringResource(Res.string.insights_year_review_trivia_optimizer_empty)
                        }
                    Text(
                        fact,
                        color = tandemPalette.text,
                        fontSize = TandemTypography.sectionTitle,
                        fontWeight = FontWeight.Medium,
                    )
                }

                null -> {}
            }
        }
    }
}

@Composable
private fun YearReviewLensChoice(
    lens: YearReviewLens,
    label: String,
    selectedLens: YearReviewLens?,
    onSelected: (YearReviewLens) -> Unit,
) {
    val selected = selectedLens == lens
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(TandemShapes.control))
            .background(if (selected) tandemPalette.accentSurface else tandemPalette.surface)
            .border(
                1.dp,
                if (selected) tandemPalette.accent else tandemPalette.outline,
                RoundedCornerShape(TandemShapes.control),
            ).selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = { onSelected(lens) },
            ).padding(horizontal = TandemSpacing.medium, vertical = TandemSpacing.extraSmall),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors =
                RadioButtonDefaults.colors(
                    selectedColor = tandemPalette.accent,
                    unselectedColor = tandemPalette.outline,
                ),
        )
        Text(label, color = tandemPalette.text, fontSize = TandemTypography.action)
    }
}
