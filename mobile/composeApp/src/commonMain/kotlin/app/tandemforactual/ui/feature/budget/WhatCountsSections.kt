@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.finishing
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.rowJumpTarget
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTextStyles
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.settings_what_counts
import app.tandemforactual.ui.generated.resources.what_counts_actual_defaults
import app.tandemforactual.ui.generated.resources.what_counts_contributions
import app.tandemforactual.ui.generated.resources.what_counts_contributions_detail
import app.tandemforactual.ui.generated.resources.what_counts_crypto
import app.tandemforactual.ui.generated.resources.what_counts_crypto_detail
import app.tandemforactual.ui.generated.resources.what_counts_hidden
import app.tandemforactual.ui.generated.resources.what_counts_hidden_detail
import app.tandemforactual.ui.generated.resources.what_counts_investments
import app.tandemforactual.ui.generated.resources.what_counts_investments_detail
import app.tandemforactual.ui.generated.resources.what_counts_loans
import app.tandemforactual.ui.generated.resources.what_counts_loans_detail
import app.tandemforactual.ui.generated.resources.what_counts_net_worth
import app.tandemforactual.ui.generated.resources.what_counts_net_worth_detail
import app.tandemforactual.ui.generated.resources.what_counts_retirement
import app.tandemforactual.ui.generated.resources.what_counts_retirement_detail
import app.tandemforactual.ui.generated.resources.what_counts_spending
import com.composables.icons.lucide.Bitcoin
import com.composables.icons.lucide.ChartNoAxesCombined
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.HandCoins
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PiggyBank
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The budget's "What counts in totals" choices: which accounts make up net worth and what counts as spending. */
@Composable
internal fun WhatCountsSections(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val planning = mobileSession.planning
    val options = planning.countingOptions
    val scope = rememberCoroutineScope()
    val enabled = !state.readOnlyMode
    val save = { next: CountingOptions ->
        scope.launch { mobileSession.finishing(state.selectedBudgetId) { budget -> planning.saveCountingOptions(budget, next) } }
    }
    Text(
        stringResource(Res.string.settings_what_counts),
        Modifier
            .fillMaxWidth()
            .padding(top = TandemSpacing.small)
            .rowJumpTarget(stringResource(Res.string.settings_what_counts))
            .semantics { heading() },
        color = tandemPalette.text,
        fontFamily = tandemAlloFamily(),
        style = TandemTextStyles.sectionTitle,
    )
    NetWorthChoices(options, enabled) { save(it) }
    SpendingChoices(options, enabled) { save(it) }
    InlineMessage(stringResource(Res.string.what_counts_actual_defaults), InlineMessageKind.INFO)
}

@Composable
private fun NetWorthChoices(
    options: CountingOptions,
    enabled: Boolean,
    onChange: (CountingOptions) -> Unit,
) {
    SectionCard(stringResource(Res.string.what_counts_net_worth), stringResource(Res.string.what_counts_net_worth_detail)) {
        ToggleRow(
            stringResource(Res.string.what_counts_retirement),
            stringResource(Res.string.what_counts_retirement_detail),
            options.retirementInNetWorth,
            enabled,
            Lucide.Hourglass,
        ) { onChange(options.copy(retirementInNetWorth = it)) }
        DividerLine()
        ToggleRow(
            stringResource(Res.string.what_counts_crypto),
            stringResource(Res.string.what_counts_crypto_detail),
            options.cryptoInNetWorth,
            enabled,
            Lucide.Bitcoin,
        ) { onChange(options.copy(cryptoInNetWorth = it)) }
        DividerLine()
        ToggleRow(
            stringResource(Res.string.what_counts_investments),
            stringResource(Res.string.what_counts_investments_detail),
            options.investmentsInNetWorth,
            enabled,
            Lucide.ChartNoAxesCombined,
        ) { onChange(options.copy(investmentsInNetWorth = it)) }
        DividerLine()
        ToggleRow(
            stringResource(Res.string.what_counts_loans),
            stringResource(Res.string.what_counts_loans_detail),
            options.debtsInNetWorth,
            enabled,
            Lucide.HandCoins,
        ) { onChange(options.copy(debtsInNetWorth = it)) }
    }
}

@Composable
private fun SpendingChoices(
    options: CountingOptions,
    enabled: Boolean,
    onChange: (CountingOptions) -> Unit,
) {
    SectionCard(stringResource(Res.string.what_counts_spending)) {
        ToggleRow(
            stringResource(Res.string.what_counts_contributions),
            stringResource(Res.string.what_counts_contributions_detail),
            options.offBudgetTransfersAsSpending,
            enabled,
            Lucide.PiggyBank,
        ) { onChange(options.copy(offBudgetTransfersAsSpending = it)) }
        DividerLine()
        ToggleRow(
            stringResource(Res.string.what_counts_hidden),
            stringResource(Res.string.what_counts_hidden_detail),
            options.hiddenCategoriesInSpending,
            enabled,
            Lucide.EyeOff,
        ) { onChange(options.copy(hiddenCategoriesInSpending = it)) }
    }
}
