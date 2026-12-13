package app.tandemforactual.ui.feature.reports

import app.tandemforactual.ui.core.state.ReportKind
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

internal fun reportChartAxisValues(
    kind: ReportKind,
    data: ReportDataBundle,
): List<Long> {
    if (kind == ReportKind.NET_WORTH) return netWorthAxisValues(data.netWorth)
    val values =
        monthlyPoints(kind, data).map { point ->
            if (kind == ReportKind.SPENDING_OVER_TIME) point.spendingMinor else maxOf(point.incomeMinor, point.spendingMinor)
        }
    val maximum = values.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    return roundedReportAxisValues(0.0, maximum.toDouble())
}

private fun netWorthAxisValues(netWorth: List<NetWorthPoint>): List<Long> {
    val values = netWorth.map(NetWorthPoint::allAccountsMinor)
    if (values.isEmpty()) return listOf(0L, 0L, 0L, 0L, 0L)
    val (minimum, maximum) = netWorthValueRange(values)
    return roundedReportAxisValues(minimum, maximum)
}

internal fun netWorthValueRange(values: List<Long>): Pair<Double, Double> {
    val observedMin = (values.minOrNull() ?: 0L).toDouble()
    val observedMax = (values.maxOrNull() ?: 0L).toDouble()
    val observedSpread = observedMax - observedMin
    val padding = if (observedSpread == 0.0) maxOf(abs(observedMin) * 0.05, 1.0) else maxOf(observedSpread * 0.08, 1.0)
    return (observedMin - padding) to (observedMax + padding)
}

internal fun roundedReportAxisValues(
    minimum: Double,
    maximum: Double,
    intervalCount: Int = 4,
): List<Long> {
    require(intervalCount > 0)
    val low = minOf(minimum, maximum)
    val high = maxOf(minimum, maximum)
    if (low == 0.0 && high == 0.0) return List(intervalCount + 1) { 0L }

    val rawStep = ((high - low) / intervalCount).coerceAtLeast(1.0)
    val magnitude = 10.0.pow(floor(log10(rawStep)))
    val normalizedStep = rawStep / magnitude
    val roundedStep =
        when {
            normalizedStep <= 1.0 -> 1.0
            normalizedStep <= 2.0 -> 2.0
            normalizedStep <= 2.5 -> 2.5
            normalizedStep <= 5.0 -> 5.0
            else -> 10.0
        } * magnitude
    val step = roundedStep.coerceAtLeast(1.0)
    val first = floor(low / step) * step
    val last = ceil(high / step) * step
    val tickCount = ((last - first) / step).toInt() + 1
    return (0 until tickCount).map { index -> (last - index * step).toLong() }
}
