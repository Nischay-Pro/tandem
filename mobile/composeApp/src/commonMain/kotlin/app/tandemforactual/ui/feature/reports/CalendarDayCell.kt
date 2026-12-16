@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.reports

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.store.CalendarDay
import app.tandemforactual.ui.core.PERCENT
import app.tandemforactual.ui.core.format.displayTransactionDate
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemPalette
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_calendar_day_description
import app.tandemforactual.ui.generated.resources.reports_calendar_day_expenses
import app.tandemforactual.ui.generated.resources.reports_calendar_day_income
import kotlin.math.ceil
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun RowScope.CalendarDayCell(
    day: CalendarDay,
    selected: Boolean,
    reveal: () -> Float,
    money: CalendarMoney,
    onClick: () -> Unit,
) {
    val palette = tandemPalette
    val shape = RoundedCornerShape(TandemShapes.small)
    val edge by animateColorAsState(
        targetValue = if (selected) palette.accent else Color.Transparent,
        animationSpec = tandemMotionSpec(tandemReduceMotion, TandemMotion.COLOR_MILLIS),
        label = "calendar-day-edge",
    )
    val description =
        stringResource(
            Res.string.reports_calendar_day_description,
            displayTransactionDate(day.date),
            money.spoken(day.income),
            money.spoken(day.expenses),
        )
    Box(
        Modifier
            .weight(1f)
            .aspectRatio(1f)
            .clip(shape)
            .background(palette.background)
            .drawBehind { drawDayBars(day, reveal(), palette) }
            .border(DAY_EDGE_WIDTH, edge, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = description
                this.selected = selected
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            day.date.takeLast(2).trimStart('0'),
            color = palette.text,
            fontSize = TandemTypography.caption,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** Money in on the left half and money out on the right: a faint tint when there's any, and a bar as tall as the day's share. */
private fun DrawScope.drawDayBars(
    day: CalendarDay,
    reveal: Float,
    palette: TandemPalette,
) {
    val half = size.width / 2
    drawDayBar(day.incomeShare, 0f, half, reveal, palette.positive)
    drawDayBar(day.expenseShare, half, half, reveal, palette.negative)
}

private fun DrawScope.drawDayBar(
    share: Double,
    left: Float,
    width: Float,
    reveal: Float,
    color: Color,
) {
    if (share <= 0.0) return
    drawRect(color.copy(alpha = DAY_TINT_ALPHA), Offset(left, 0f), Size(width, size.height))
    val height = size.height * calendarBarFraction(share) * reveal
    drawRect(color.copy(alpha = DAY_BAR_ALPHA), Offset(left, size.height - height), Size(width, height))
}

/** A day's bar height as a share of the cell: Actual rounds each share up to the next whole percent. */
internal fun calendarBarFraction(share: Double): Float = (ceil(share * PERCENT) / PERCENT).toFloat()

@Composable
internal fun CalendarDayDetail(
    day: CalendarDay,
    money: CalendarMoney,
) {
    val palette = tandemPalette
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.xxSmall)) {
        Text(displayTransactionDate(day.date), color = palette.text, fontSize = TandemTypography.body, fontWeight = FontWeight.SemiBold)
        Text(
            stringResource(Res.string.reports_calendar_day_income, money.amount(day.income), money.share(day.incomeShare)),
            color = palette.positive,
            fontSize = TandemTypography.caption,
            style = tabularTextStyle,
        )
        Text(
            stringResource(Res.string.reports_calendar_day_expenses, money.amount(day.expenses), money.share(day.expenseShare)),
            color = palette.negative,
            fontSize = TandemTypography.caption,
            style = tabularTextStyle,
        )
    }
}

private val DAY_EDGE_WIDTH = 2.dp
private const val DAY_TINT_ALPHA = 0.2f
private const val DAY_BAR_ALPHA = 0.9f
