@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemShapes
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_biggest_purchase
import app.tandemforactual.ui.generated.resources.insights_year_review_by_category
import app.tandemforactual.ui.generated.resources.insights_year_review_by_payee
import app.tandemforactual.ui.generated.resources.insights_year_review_day_payments
import app.tandemforactual.ui.generated.resources.insights_year_review_most_expensive_day
import app.tandemforactual.ui.generated.resources.insights_year_review_no_payees
import com.composables.icons.lucide.ArrowUpRight
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun YearReviewBreakdown(
    state: AppState,
    report: YearReviewFigures,
) {
    YearReviewCategories(state, report.categories)
    YearReviewPayees(state, report.payees)
}

@Composable
private fun YearReviewCategories(
    state: AppState,
    categories: List<YearReviewCategory>,
) {
    val maximum = categories.maxOfOrNull { it.spendingMinor }?.coerceAtLeast(1L) ?: 1L
    SectionCard(stringResource(Res.string.insights_year_review_by_category)) {
        categories.forEachIndexed { index, category ->
            if (index > 0) DividerLine()
            YearReviewCategoryRow(state, category, index, maximum)
        }
    }
}

@Composable
private fun YearReviewCategoryRow(
    state: AppState,
    category: YearReviewCategory,
    index: Int,
    maximum: Long,
) {
    val stackDetails = LocalDensity.current.fontScale >= 1.3f
    Column(
        Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        if (stackDetails) {
            Text(maskedName(category.name), color = tandemPalette.text, fontSize = TandemTypography.body)
            Text(
                state.maskedCurrency(category.spendingMinor),
                color = tandemPalette.text,
                fontSize = TandemTypography.compactBody,
                style = tabularTextStyle,
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    maskedName(category.name),
                    modifier = Modifier.weight(1f),
                    color = tandemPalette.text,
                    fontSize = TandemTypography.body,
                )
                Text(
                    state.maskedCurrency(category.spendingMinor),
                    color = tandemPalette.text,
                    fontSize = TandemTypography.compactBody,
                    style = tabularTextStyle,
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(TandemShapes.small))
                .background(tandemPalette.raised),
        ) {
            Box(
                Modifier
                    .fillMaxWidth((category.spendingMinor.toFloat() / maximum.toFloat()).coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(tandemPalette.categories[index % tandemPalette.categories.size]),
            )
        }
    }
}

@Composable
private fun YearReviewPayees(
    state: AppState,
    payees: List<YearReviewPayee>,
) {
    if (payees.isEmpty()) {
        InlineMessage(stringResource(Res.string.insights_year_review_no_payees), InlineMessageKind.INFO)
        return
    }
    SectionCard(stringResource(Res.string.insights_year_review_by_payee)) {
        payees.forEachIndexed { index, payee ->
            if (index > 0) DividerLine()
            YearReviewPayeeRow(state, payee)
        }
    }
}

@Composable
private fun YearReviewPayeeRow(
    state: AppState,
    payee: YearReviewPayee,
) {
    val stackDetails = LocalDensity.current.fontScale >= 1.3f
    Row(
        Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
    ) {
        Icon(
            Lucide.ArrowUpRight,
            contentDescription = null,
            modifier = Modifier.size(TandemIconSize.medium),
            tint = tandemPalette.muted,
        )
        if (stackDetails) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
                Text(maskedName(payee.name), color = tandemPalette.text, fontSize = TandemTypography.body)
                Text(
                    state.maskedCurrency(payee.spendingMinor),
                    color = tandemPalette.text,
                    fontSize = TandemTypography.compactBody,
                    style = tabularTextStyle,
                )
            }
        } else {
            Text(
                maskedName(payee.name),
                modifier = Modifier.weight(1f),
                color = tandemPalette.text,
                fontSize = TandemTypography.body,
            )
            Text(
                state.maskedCurrency(payee.spendingMinor),
                color = tandemPalette.text,
                fontSize = TandemTypography.compactBody,
                style = tabularTextStyle,
            )
        }
    }
}

@Composable
internal fun YearReviewHighlights(
    state: AppState,
    report: YearReviewFigures,
) {
    val purchase = report.biggestPurchase
    val busiest = report.busiestDay
    if (purchase == null && busiest == null) return
    SectionCard(stringResource(Res.string.insights_year_review_biggest_purchase)) {
        purchase?.let { YearReviewPurchaseHighlight(state, it) }
        if (purchase != null && busiest != null) DividerLine()
        busiest?.let { YearReviewBusiestDayHighlight(state, it) }
    }
}

@Composable
private fun YearReviewPurchaseHighlight(
    state: AppState,
    purchase: YearReviewPurchase,
) {
    Column(
        Modifier.fillMaxWidth().padding(TandemSpacing.large),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        Text(
            maskedName(purchase.payee),
            color = tandemPalette.text,
            fontSize = TandemTypography.cardTitle,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            state.maskedCurrency(purchase.amountMinor),
            color = tandemPalette.accent,
            fontSize = TandemTypography.heroTitle,
            fontWeight = FontWeight.SemiBold,
            style = tabularTextStyle,
        )
        Text(
            "${maskedName(purchase.category)} · ${formatLiveDate(purchase.date)}",
            color = tandemPalette.muted,
            fontSize = TandemTypography.compactBody,
        )
    }
}

@Composable
private fun YearReviewBusiestDayHighlight(
    state: AppState,
    busiest: YearReviewBusiestDay,
) {
    Column(
        Modifier.fillMaxWidth().padding(TandemSpacing.large),
        verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall),
    ) {
        Text(
            stringResource(Res.string.insights_year_review_most_expensive_day),
            color = tandemPalette.muted,
            fontSize = TandemTypography.label,
        )
        Text(
            formatLiveDate(busiest.date),
            color = tandemPalette.text,
            fontSize = TandemTypography.cardTitle,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            pluralStringResource(
                Res.plurals.insights_year_review_day_payments,
                busiest.purchaseCount,
                state.maskedCurrency(busiest.amountMinor),
                busiest.purchaseCount,
            ),
            color = tandemPalette.muted,
            fontSize = TandemTypography.compactBody,
            style = tabularTextStyle,
        )
    }
}
