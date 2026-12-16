@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.planning

import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.DebtKind
import app.tandemforactual.data.planning.DebtTerms
import app.tandemforactual.data.planning.PlanningMath
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.ui.formatRateBasisPoints
import app.tandemforactual.ui.design.money.tabularTextStyle
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.planning_debt_add_apr_minimum
import app.tandemforactual.ui.generated.resources.planning_debt_apr_add_minimum
import app.tandemforactual.ui.generated.resources.planning_debt_apr_minimum
import app.tandemforactual.ui.generated.resources.planning_debt_kind_card
import app.tandemforactual.ui.generated.resources.planning_debt_kind_loan
import app.tandemforactual.ui.generated.resources.planning_debt_minimum_only
import app.tandemforactual.ui.generated.resources.planning_debt_minimum_short
import app.tandemforactual.ui.generated.resources.planning_debt_not_counted
import app.tandemforactual.ui.generated.resources.planning_debt_paid_in_full
import app.tandemforactual.ui.generated.resources.planning_debt_your_debts
import app.tandemforactual.ui.generated.resources.planning_debt_your_debts_detail
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Every debt with its rate and minimum in view, tap to edit, and what paying only the minimum on a card costs. */
@Composable
internal fun YourDebts(
    debts: List<LiveAccountSummary>,
    termsFor: (LiveAccountSummary) -> DebtTerms?,
    state: AppState,
    onEdit: (LiveAccountSummary) -> Unit,
) {
    SectionCard(stringResource(Res.string.planning_debt_your_debts), stringResource(Res.string.planning_debt_your_debts_detail)) {
        debts.forEachIndexed { index, account ->
            if (index > 0) DividerLine()
            val terms = termsFor(account)
            val owed = -(account.balanceMinor ?: 0)
            val apr = terms?.aprBasisPoints
            val minimum = terms?.minimumPaymentMinor
            ListRow(
                account.name,
                listOfNotNull(
                    debtKindLabel(terms?.kind),
                    debtTermsDetail(terms, state),
                ).joinToString(" · "),
                state.maskedCurrency(owed),
                leading = RowLeading.Account(account.name),
                onClick = {
                    onEdit(account)
                },
            )
            val unpaidCard = terms?.kind == DebtKind.CARD && terms.paysInFull.not()
            if (unpaidCard && apr != null && minimum != null) MinimumOnlyCost(state, owed, apr, minimum)
        }
    }
}

@Composable
private fun debtKindLabel(kind: DebtKind?): String? =
    when (kind) {
        DebtKind.CARD -> stringResource(Res.string.planning_debt_kind_card)
        DebtKind.LOAN -> stringResource(Res.string.planning_debt_kind_loan)
        else -> null
    }

@Composable
private fun debtTermsDetail(
    terms: DebtTerms?,
    state: AppState,
): String {
    val apr = terms?.aprBasisPoints
    val minimum = terms?.minimumPaymentMinor
    return when {
        terms?.paysInFull == true -> {
            stringResource(Res.string.planning_debt_paid_in_full)
        }

        apr != null && minimum != null -> {
            stringResource(Res.string.planning_debt_apr_minimum, formatRateBasisPoints(apr), state.maskedCurrency(minimum))
        }

        apr != null -> {
            stringResource(Res.string.planning_debt_apr_add_minimum, formatRateBasisPoints(apr))
        }

        else -> {
            stringResource(Res.string.planning_debt_add_apr_minimum)
        }
    }
}

@Composable
private fun MinimumOnlyCost(
    state: AppState,
    owed: Long,
    apr: Int,
    minimum: Long,
) {
    val estimate = PlanningMath.payoff(owed, apr, minimum)
    Text(
        estimate?.let {
            pluralStringResource(
                Res.plurals.planning_debt_minimum_only,
                it.months,
                it.months,
                state.maskedCurrency(it.totalInterestMinor),
            )
        } ?: stringResource(Res.string.planning_debt_minimum_short),
        Modifier.padding(start = TandemSpacing.large, end = TandemSpacing.large, bottom = TandemSpacing.medium),
        color = if (estimate == null) tandemPalette.negative else tandemPalette.muted,
        fontSize = TandemTypography.label,
        style = tabularTextStyle,
    )
}

/** Debts the plan can't count: not paid in full each month, yet missing an APR or a minimum. */
internal fun debtsWithoutDetails(
    debts: List<LiveAccountSummary>,
    termsFor: (LiveAccountSummary) -> DebtTerms?,
): Int =
    debts.count { account ->
        val terms = termsFor(account)
        when {
            terms == null -> true
            terms.paysInFull -> false
            else -> terms.aprBasisPoints == null || terms.minimumPaymentMinor == null
        }
    }

/** How many debts the plan leaves out because their APR or minimum is still missing. */
@Composable
internal fun DebtsNotCounted(count: Int) {
    if (count > 0) {
        Text(
            pluralStringResource(Res.plurals.planning_debt_not_counted, count, count),
            color = tandemPalette.muted,
            fontSize = TandemTypography.compactBody,
        )
    }
}
