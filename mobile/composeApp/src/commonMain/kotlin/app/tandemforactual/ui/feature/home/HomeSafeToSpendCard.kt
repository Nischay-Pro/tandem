@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.dailyAllowance
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.state.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.state.LiveBudgetMonthSummary
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.money.PrivacyAmountText
import app.tandemforactual.ui.design.money.withTabularFigures
import app.tandemforactual.ui.design.theme.TandemIconSize
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTextStyles
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.home_open_budget
import app.tandemforactual.ui.generated.resources.home_safe_to_spend_left
import app.tandemforactual.ui.generated.resources.home_safe_to_spend_over
import app.tandemforactual.ui.generated.resources.module_safe_to_spend
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What's left in this month's categories and its even split over the days left, as the watch shows it. */
internal data class SafeToSpend(
    val leftMinor: Long,
    val perDayMinor: Long,
    val daysLeft: Int,
)

/**
 * Today's figure for [month], or null unless it is the current month; a tracking budget needs something budgeted,
 * since without a plan everything spent would read as overspent.
 */
internal fun safeToSpend(
    month: LiveBudgetMonthSummary?,
    monthId: String,
    todayIso: String,
    tracking: Boolean,
): SafeToSpend? {
    if (month == null || monthId != todayIso.take(7)) return null
    val left = month.totalBalanceMinor ?: return null
    if (tracking && (month.totalBudgetedMinor ?: 0L) == 0L) return null
    val allowance = dailyAllowance(left, todayIso)
    return SafeToSpend(left, allowance.perDayMinor, allowance.daysLeft)
}

/** Today's safe-to-spend amount large, with what's left this month and the days remaining under it. */
@Composable
internal fun HomeSafeToSpendCard(
    figure: SafeToSpend,
    settings: BudgetDisplaySettings?,
    hideAmounts: Boolean,
    onOpenBudget: () -> Unit,
) {
    val palette = tandemPalette
    val over = figure.leftMinor < 0
    SurfaceCard(onClick = onOpenBudget, onClickLabel = stringResource(Res.string.home_open_budget)) {
        Row(
            Modifier.fillMaxWidth().padding(TandemSpacing.large),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TandemSpacing.medium),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
                Text(
                    stringResource(Res.string.module_safe_to_spend),
                    color = palette.text,
                    style = TandemTextStyles.title,
                )
                PrivacyAmountText(
                    formatCurrency(figure.perDayMinor, settings),
                    hideAmounts,
                    color = if (over) palette.negative else palette.text,
                    fontSize = TandemTypography.amount,
                    fontWeight = FontWeight.Bold,
                    fractionDigits = settings?.currencyFractionDigits ?: 2,
                    animateChanges = true,
                )
                Text(
                    if (over) {
                        pluralStringResource(Res.plurals.home_safe_to_spend_over, figure.daysLeft, figure.daysLeft)
                    } else {
                        val left = if (hideAmounts) HIDDEN_AMOUNT else formatCurrency(figure.leftMinor, settings)
                        pluralStringResource(Res.plurals.home_safe_to_spend_left, figure.daysLeft, left, figure.daysLeft)
                    },
                    color = if (over) palette.negative else palette.muted,
                    style = TandemTextStyles.label.withTabularFigures(),
                )
            }
            Icon(Lucide.ChevronRight, contentDescription = null, modifier = Modifier.size(TandemIconSize.medium), tint = palette.muted)
        }
    }
}
