@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.planning

import androidx.compose.runtime.Composable
import app.tandemforactual.data.planning.DebtEffect
import app.tandemforactual.data.planning.ExtraMoneyComparison
import app.tandemforactual.ui.core.TENTHS_PER_UNIT
import app.tandemforactual.ui.core.format.formatInteger
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.ui.maskedName
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.planning_extra_before_you_decide
import app.tandemforactual.ui.generated.resources.planning_extra_before_you_decide_detail
import app.tandemforactual.ui.generated.resources.planning_extra_cash_cushion
import app.tandemforactual.ui.generated.resources.planning_extra_cushion_add
import app.tandemforactual.ui.generated.resources.planning_extra_cushion_covers
import app.tandemforactual.ui.generated.resources.planning_extra_debt
import app.tandemforactual.ui.generated.resources.planning_extra_debt_add
import app.tandemforactual.ui.generated.resources.planning_extra_debt_clears
import app.tandemforactual.ui.generated.resources.planning_extra_debt_saves
import app.tandemforactual.ui.generated.resources.planning_extra_debt_saves_sooner
import app.tandemforactual.ui.generated.resources.planning_extra_employer_match
import app.tandemforactual.ui.generated.resources.planning_extra_goal_add
import app.tandemforactual.ui.generated.resources.planning_extra_goal_funded
import app.tandemforactual.ui.generated.resources.planning_extra_match_add
import app.tandemforactual.ui.generated.resources.planning_extra_match_more
import app.tandemforactual.ui.generated.resources.planning_extra_match_on_track
import app.tandemforactual.ui.generated.resources.planning_extra_months
import app.tandemforactual.ui.generated.resources.planning_extra_savings_goal
import app.tandemforactual.ui.generated.resources.planning_extra_where
import app.tandemforactual.ui.generated.resources.planning_extra_where_detail
import com.composables.icons.lucide.Briefcase
import com.composables.icons.lucide.Flag
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PiggyBank
import com.composables.icons.lucide.TrendingDown
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Each place the extra could go, with its trade-off, or a way to add the details it needs. */
@Composable
internal fun ExtraMoneyOptions(
    comparison: ExtraMoneyComparison,
    money: (Long) -> String,
    open: (AppRoute) -> Unit,
) {
    val extra = money(comparison.extraMinor)
    SectionCard(stringResource(Res.string.planning_extra_where), stringResource(Res.string.planning_extra_where_detail)) {
        val match = comparison.matchGainMinor
        ListRow(
            title = stringResource(Res.string.planning_extra_employer_match),
            subtitle = matchSubtitle(match, money),
            leading = RowLeading.Icon(Lucide.Briefcase),
            onClick = if (match == null) ({ open(AppRoute.RETIREMENT) }) else null,
        )
        DividerLine()
        val debt = comparison.debt
        ListRow(
            title = stringResource(Res.string.planning_extra_debt),
            subtitle = debtSubtitle(debt, money),
            leading = RowLeading.Icon(Lucide.TrendingDown),
            onClick = if (debt == null) ({ open(AppRoute.DEBT_PAYOFF) }) else null,
        )
        DividerLine()
        val buffer = comparison.buffer
        ListRow(
            title = stringResource(Res.string.planning_extra_cash_cushion),
            subtitle =
                buffer?.let {
                    stringResource(Res.string.planning_extra_cushion_covers, tenths(it.tenthsNow), tenths(it.tenthsAfterYear), extra)
                } ?: stringResource(Res.string.planning_extra_cushion_add),
            leading = RowLeading.Icon(Lucide.PiggyBank),
        )
        DividerLine()
        val goal = comparison.goal
        ListRow(
            title = stringResource(Res.string.planning_extra_savings_goal),
            subtitle =
                goal?.let {
                    stringResource(Res.string.planning_extra_goal_funded, maskedName(it.goal.name), months(it.months))
                } ?: stringResource(Res.string.planning_extra_goal_add),
            leading = RowLeading.Icon(Lucide.Flag),
            onClick = if (goal == null) ({ open(AppRoute.GOAL_TIMELINE) }) else null,
        )
        DividerLine()
        ListRow(
            title = stringResource(Res.string.planning_extra_before_you_decide),
            subtitle = stringResource(Res.string.planning_extra_before_you_decide_detail),
            leading = RowLeading.Icon(Lucide.Info),
        )
    }
}

@Composable
private fun matchSubtitle(
    match: Long?,
    money: (Long) -> String,
): String =
    when {
        match == null -> stringResource(Res.string.planning_extra_match_add)
        match > 0 -> stringResource(Res.string.planning_extra_match_more, money(match))
        else -> stringResource(Res.string.planning_extra_match_on_track)
    }

@Composable
private fun debtSubtitle(
    debt: DebtEffect?,
    money: (Long) -> String,
): String {
    val saved = debt?.interestSavedMinor
    return when {
        debt == null -> stringResource(Res.string.planning_extra_debt_add)
        saved == null -> stringResource(Res.string.planning_extra_debt_clears, months(debt.monthsWithExtra))
        debt.monthsSooner == 0 -> stringResource(Res.string.planning_extra_debt_saves, money(saved))
        else -> stringResource(Res.string.planning_extra_debt_saves_sooner, money(saved), months(debt.monthsSooner ?: 0))
    }
}

@Composable
private fun months(count: Int): String = months(count.toLong())

@Composable
private fun months(count: Long): String = pluralStringResource(Res.plurals.planning_extra_months, count.toInt(), formatInteger(count))

private fun tenths(value: Long) =
    if (value % TENTHS_PER_UNIT == 0L) "${value / TENTHS_PER_UNIT}" else "${value / TENTHS_PER_UNIT}.${value % TENTHS_PER_UNIT}"
