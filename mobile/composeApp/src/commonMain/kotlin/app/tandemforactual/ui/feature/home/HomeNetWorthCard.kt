@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.home

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.counting.CountedMoney
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.observeAccountDailyActivity
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.format.BudgetCurrencyConverter
import app.tandemforactual.ui.core.format.budgetCurrencyConverter
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.format.rememberTodayIsoDate
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.HomeModule
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.MonthNetWorth
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.core.state.netWorthByMonth
import app.tandemforactual.ui.core.state.recentMonthIds
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.badgeSurface
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.money.withTabularFigures
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTextStyles
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.home_net_worth_change
import app.tandemforactual.ui.generated.resources.home_net_worth_open
import app.tandemforactual.ui.generated.resources.module_net_worth
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TrendingDown
import com.composables.icons.lucide.TrendingUp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.stringResource

private const val NET_WORTH_SPARKLINE_MONTHS = 6

private const val SPARKLINE_REVEAL_MILLIS = TandemMotion.ROUTE_MILLIS * 3

/** The Home net worth card for the open accounts; tapping it opens the net worth report. */
@Composable
internal fun HomeNetWorthEntry(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    open: List<LiveAccountSummary>,
    settings: BudgetDisplaySettings?,
) {
    val converter = mobileSession.budgetCurrencyConverter(state)
    val total = rememberHomeBalances(state, mobileSession)?.let { homeAccountRows(HomeModule.NET_WORTH, open, it).second } ?: return
    NetWorthHomeCard(
        total.totalMinor,
        rememberNetWorthHistory(mobileSession, state.selectedBudgetId, open, converter),
        settings,
        state.privacyModeEnabled,
        total,
    ) {
        state.selectedReportKindName = ReportKind.NET_WORTH.name
        navigation.open(AppRoute.REPORT_DETAIL)
    }
}

/** Net worth large at the top, how it moved since last month and a six-month sparkline; tapping opens the net worth report. */
@Composable
internal fun NetWorthHomeCard(
    totalMinor: Long,
    history: List<MonthNetWorth>,
    settings: BudgetDisplaySettings?,
    hideAmounts: Boolean,
    total: CountedMoney? = null,
    onOpenReport: () -> Unit,
) {
    val palette = tandemPalette
    SurfaceCard(onClick = onOpenReport, onClickLabel = stringResource(Res.string.home_net_worth_open)) {
        Row(
            Modifier.fillMaxWidth().padding(TandemSpacing.large),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                Text(stringResource(Res.string.module_net_worth), color = palette.text, style = TandemTextStyles.title)
                PrivacyAmountText(
                    formatCurrency(totalMinor, settings),
                    hideAmounts,
                    color = palette.text,
                    fontSize = TandemTypography.amount,
                    fontWeight = FontWeight.Bold,
                    fractionDigits = settings?.currencyFractionDigits ?: 2,
                    animateChanges = true,
                )
                netWorthMonthChange(history, totalMinor)?.let { NetWorthChangeBadge(it, settings, hideAmounts) }
                if (history.size > 1) NetWorthSparkline(history.map(MonthNetWorth::netMinor))
                MissingRatesNote(total)
            }
            Icon(Lucide.ChevronRight, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = palette.muted)
        }
    }
}

/** The change since last month's close, or null until there is a last month to compare with. */
internal fun netWorthMonthChange(
    history: List<MonthNetWorth>,
    totalMinor: Long,
): Long? = history.getOrNull(history.size - 2)?.let { totalMinor - it.netMinor }

/** The change written with its sign, such as +$120.00, or masked while amounts are hidden. */
internal fun netWorthChangeText(
    changeMinor: Long,
    settings: BudgetDisplaySettings?,
    hideAmounts: Boolean,
): String =
    when {
        hideAmounts -> HIDDEN_AMOUNT
        changeMinor > 0 -> "+${formatCurrency(changeMinor, settings)}"
        else -> formatCurrency(changeMinor, settings)
    }

@Composable
private fun NetWorthChangeBadge(
    changeMinor: Long,
    settings: BudgetDisplaySettings?,
    hideAmounts: Boolean,
) {
    val palette = tandemPalette
    val color =
        when {
            hideAmounts || changeMinor == 0L -> palette.muted
            changeMinor > 0 -> palette.positive
            else -> palette.negative
        }
    Row(
        Modifier
            .badgeSurface(color, RoundedCornerShape(TandemShapes.control))
            .padding(horizontal = TandemSpacing.small, vertical = TandemSpacing.extraSmall),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        if (!hideAmounts && changeMinor != 0L) {
            Icon(
                if (changeMinor > 0) Lucide.TrendingUp else Lucide.TrendingDown,
                contentDescription = null,
                modifier = Modifier.size(TandemIconSize.small),
                tint = color,
            )
        }
        Text(
            stringResource(Res.string.home_net_worth_change, netWorthChangeText(changeMinor, settings, hideAmounts)),
            color = color,
            style = TandemTextStyles.label.withTabularFigures(),
        )
    }
}

/** The months' closing net worth as a small line drawn left to right, scaled to its own low and high. */
@Composable
private fun NetWorthSparkline(values: List<Long>) {
    val palette = tandemPalette
    val reveal = remember(values) { Animatable(0f) }
    val reduceMotion = tandemReduceMotion
    LaunchedEffect(values) { reveal.animateTo(1f, tandemMotionSpec(reduceMotion, SPARKLINE_REVEAL_MILLIS)) }
    val accent = palette.accent
    Spacer(
        Modifier.fillMaxWidth().height(SparklineHeight).drawWithCache {
            val low = values.min()
            val span = (values.max() - low).coerceAtLeast(1L).toFloat()
            val inset = 3.dp.toPx()
            val points =
                values.mapIndexed { index, value ->
                    Offset(size.width * index / (values.size - 1), size.height - inset - (size.height - inset * 2) * ((value - low) / span))
                }
            val line = Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) } }
            val fill =
                Path().apply {
                    moveTo(points.first().x, size.height)
                    points.forEach { lineTo(it.x, it.y) }
                    lineTo(points.last().x, size.height)
                    close()
                }
            val fillBrush = Brush.verticalGradient(listOf(accent.copy(alpha = 0.22f), accent.copy(alpha = 0f)))
            val stroke = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val dotRadius = 3.dp.toPx()
            onDrawBehind {
                clipRect(right = size.width * reveal.value) {
                    drawPath(fill, fillBrush)
                    drawPath(line, accent, style = stroke)
                }
                drawCircle(accent, dotRadius, points.last(), alpha = reveal.value)
            }
        },
    )
}

private val SparklineHeight = 48.dp

/** Each of the last six months' closing net worth for the open accounts, updating as transactions sync. */
@Composable
internal fun rememberNetWorthHistory(
    mobileSession: TandemMobileSession,
    budgetId: String,
    accounts: List<LiveAccountSummary>,
    converter: BudgetCurrencyConverter,
): List<MonthNetWorth> {
    val repository = mobileSession.repository
    val today = rememberTodayIsoDate()
    val history =
        remember(repository, budgetId, today, accounts, converter) {
            repository
                ?.takeIf { budgetId.isNotBlank() }
                ?.observeAccountDailyActivity(budgetId, today)
                ?.map { days -> netWorthByMonth(days, accounts, recentMonthIds(today, NET_WORTH_SPARKLINE_MONTHS), today, converter) }
                ?.flowOn(Dispatchers.Default)
                ?: flowOf(emptyList())
        }
    return history.collectAsState(emptyList()).value
}
