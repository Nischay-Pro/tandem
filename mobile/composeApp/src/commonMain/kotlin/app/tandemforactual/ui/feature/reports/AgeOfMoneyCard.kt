@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.flow.AgeOfMoney
import app.tandemforactual.data.store.observeRecords
import app.tandemforactual.data.store.readAgeOfMoney
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.TRANSACTION_RECORD
import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.format.formatShortMonth
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.yearOf
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.ReportInsight
import app.tandemforactual.ui.design.buttons.MIN_TOUCH_TARGET
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.charts.AreaChart
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.EmptyState
import app.tandemforactual.ui.design.feedback.ErrorState
import app.tandemforactual.ui.design.feedback.LoadState
import app.tandemforactual.ui.design.feedback.LoadingContent
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.help_disclosure_collapsed
import app.tandemforactual.ui.generated.resources.help_disclosure_expanded
import app.tandemforactual.ui.generated.resources.insights_days
import app.tandemforactual.ui.generated.resources.report_load_failed
import app.tandemforactual.ui.generated.resources.reports_age_of_money_explain
import app.tandemforactual.ui.generated.resources.reports_age_of_money_help
import app.tandemforactual.ui.generated.resources.reports_age_of_money_month_end
import app.tandemforactual.ui.generated.resources.reports_age_of_money_not_enough
import app.tandemforactual.ui.generated.resources.reports_age_of_money_not_enough_detail
import app.tandemforactual.ui.generated.resources.reports_age_of_money_today
import app.tandemforactual.ui.generated.resources.reports_age_of_money_trend
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Age of Money on the Reports screen, worked out again whenever this device's transactions change. */
@Composable
internal fun AgeOfMoneyCard(
    budgetId: String,
    mobileSession: TandemMobileSession,
) {
    var attempt by remember { mutableIntStateOf(0) }
    val load by rememberAgeOfMoney(budgetId, mobileSession, attempt)
    AgeOfMoneyCardView(load) { attempt += 1 }
}

@Composable
private fun rememberAgeOfMoney(
    budgetId: String,
    mobileSession: TandemMobileSession,
    attempt: Int,
): State<LoadState<AgeOfMoney>> =
    produceState<LoadState<AgeOfMoney>>(LoadState.Loading, budgetId, mobileSession.repository, attempt) {
        val repository = mobileSession.repository ?: return@produceState
        repository
            .observeRecords(budgetId, TRANSACTION_RECORD)
            .map {
                val age = withContext(Dispatchers.Default) { repository.readAgeOfMoney(budgetId, platformTodayIsoDate(), TREND_MONTHS) }
                LoadState.of(age) { it.days == null }
            }.catch { emit(LoadState.Error(it)) }
            .collect { value = it }
    }

/** The card itself: tapping its title explains the figure; with too little history it says so instead of guessing. */
@Composable
internal fun AgeOfMoneyCardView(
    load: LoadState<AgeOfMoney>,
    onRetry: () -> Unit,
) {
    var explained by rememberSaveable { mutableStateOf(false) }
    SurfaceCard {
        Column(
            Modifier.padding(TandemSpacing.large),
            verticalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            AgeOfMoneyHeader(explained) { explained = !explained }
            AnimatedReveal(visible = explained) {
                Text(
                    stringResource(Res.string.reports_age_of_money_help),
                    color = tandemPalette.muted,
                    fontSize = TandemTypography.label,
                    lineHeight = TandemTypography.compactLineHeight,
                )
            }
            LoadingContent(
                load,
                loading = { ReportChartSkeleton(TREND_HEIGHT) },
                empty = {
                    EmptyState(
                        stringResource(Res.string.reports_age_of_money_not_enough),
                        stringResource(Res.string.reports_age_of_money_not_enough_detail),
                    )
                },
                error = { ErrorState(stringResource(Res.string.report_load_failed), onRetry) },
            ) { age ->
                AgeOfMoneyContent(age)
            }
        }
    }
}

@Composable
private fun AgeOfMoneyHeader(
    explained: Boolean,
    onToggle: () -> Unit,
) {
    val palette = tandemPalette
    val expansion = stringResource(if (explained) Res.string.help_disclosure_expanded else Res.string.help_disclosure_collapsed)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = MIN_TOUCH_TARGET)
            .clip(RoundedCornerShape(TandemShapes.medium))
            .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.reports_age_of_money_explain), onClick = onToggle)
            .semantics { stateDescription = expansion }
            .padding(vertical = TandemSpacing.extraSmall),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        Icon(Lucide.Hourglass, contentDescription = null, modifier = Modifier.size(TandemIconSize.large), tint = palette.accent)
        Text(
            stringResource(ReportInsight.AGE_OF_MONEY.title),
            modifier = Modifier.weight(1f),
            color = palette.text,
            fontSize = TandemTypography.cardTitle,
            fontWeight = FontWeight.SemiBold,
        )
        Icon(Lucide.Info, contentDescription = null, modifier = Modifier.size(TandemIconSize.large), tint = palette.muted)
    }
}

/** Today's value in days, or the month end being touched on the trend below it. */
@Composable
private fun AgeOfMoneyContent(age: AgeOfMoney) {
    val palette = tandemPalette
    val points = age.trend
    var scrub by remember(age) { mutableStateOf<Int?>(null) }
    val pointDays = points.map { pluralStringResource(Res.plurals.insights_days, it.days, it.days) }
    val touched = scrub?.let { points.getOrNull(it) }
    val days = touched?.days ?: age.days ?: 0
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        Text(
            pluralStringResource(Res.plurals.insights_days, days, days),
            color = palette.text,
            fontSize = TandemTypography.pageTitle,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            if (touched == null) {
                stringResource(Res.string.reports_age_of_money_today)
            } else {
                stringResource(Res.string.reports_age_of_money_month_end, ageOfMoneyMonth(touched.month, short = false))
            },
            color = palette.muted,
            fontSize = TandemTypography.label,
        )
        if (points.size > 1) {
            AreaChart(
                points.map { it.days.toLong() },
                stringResource(Res.string.reports_age_of_money_trend),
                height = TREND_HEIGHT,
                selected = scrub,
                accessibilityPointDescription = { index -> "${ageOfMoneyMonth(points[index].month, short = false)}, ${pointDays[index]}" },
                edgeLabels = ageOfMoneyMonth(points.first().month, short = true) to ageOfMoneyMonth(points.last().month, short = true),
                onScrub = { scrub = it },
            )
        }
    }
}

private fun ageOfMoneyMonth(
    month: String,
    short: Boolean,
): String {
    val year = yearOf(month).toInt()
    val number = month.substring(5, 7).toInt()
    return if (short) formatShortMonth(year, number) else formatMonth(year, number)
}

private val TREND_HEIGHT = 120.dp
private const val TREND_MONTHS = MONTHS_PER_YEAR
