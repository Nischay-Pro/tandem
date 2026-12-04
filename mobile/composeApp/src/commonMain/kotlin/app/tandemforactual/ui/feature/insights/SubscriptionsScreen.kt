@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.planning.Cadence
import app.tandemforactual.data.planning.RecurringCharge
import app.tandemforactual.data.planning.RecurringCharges
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.RecordNames
import app.tandemforactual.ui.core.state.formatLiveDate
import app.tandemforactual.ui.core.state.maskedCurrency
import app.tandemforactual.ui.core.state.rememberBudgetTransactions
import app.tandemforactual.ui.core.state.rememberRecordNames
import app.tandemforactual.ui.design.feedback.EmptyStateCard
import app.tandemforactual.ui.design.feedback.LoadState
import app.tandemforactual.ui.design.feedback.LoadingContent
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.rows.SkeletonRows
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.PageColumns
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemAlloFamily
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.backup_interval_weekly
import app.tandemforactual.ui.generated.resources.insights_subscriptions_active
import app.tandemforactual.ui.generated.resources.insights_subscriptions_active_detail
import app.tandemforactual.ui.generated.resources.insights_subscriptions_active_title
import app.tandemforactual.ui.generated.resources.insights_subscriptions_last_charged
import app.tandemforactual.ui.generated.resources.insights_subscriptions_monthly
import app.tandemforactual.ui.generated.resources.insights_subscriptions_next_around
import app.tandemforactual.ui.generated.resources.insights_subscriptions_none
import app.tandemforactual.ui.generated.resources.insights_subscriptions_none_detail
import app.tandemforactual.ui.generated.resources.insights_subscriptions_note
import app.tandemforactual.ui.generated.resources.insights_subscriptions_price_increases
import app.tandemforactual.ui.generated.resources.insights_subscriptions_price_increases_detail
import app.tandemforactual.ui.generated.resources.insights_subscriptions_price_rise
import app.tandemforactual.ui.generated.resources.insights_subscriptions_scheduled
import app.tandemforactual.ui.generated.resources.insights_subscriptions_stopped
import app.tandemforactual.ui.generated.resources.insights_subscriptions_stopped_detail
import app.tandemforactual.ui.generated.resources.insights_subscriptions_up_percent
import app.tandemforactual.ui.generated.resources.shared_bills_every_3_months
import app.tandemforactual.ui.generated.resources.shared_bills_every_month
import app.tandemforactual.ui.generated.resources.shared_bills_yearly
import app.tandemforactual.ui.generated.resources.sync_value_unknown_payee
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Subscriptions and other charges that repeat, what they cost each month, and which have gone up or stopped. */
@Composable
internal fun SubscriptionsScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    schedules: List<LiveScheduleSummary>,
) {
    val transactions = rememberBudgetTransactions(state, mobileSession)
    val names = mobileSession.rememberRecordNames()
    val today = platformTodayIsoDate()
    val found = remember(transactions, today) { transactions?.let { RecurringCharges.find(it, today) } }
    LoadingContent(
        LoadState.of(found, List<RecurringCharge>::isEmpty),
        Modifier.fillMaxSize(),
        loading = { PageColumn(verticalSpacing = TandemSpacing.large) { SkeletonRows() } },
        empty = {
            PageColumn(verticalSpacing = TandemSpacing.large) {
                EmptyStateCard(
                    stringResource(Res.string.insights_subscriptions_none),
                    stringResource(Res.string.insights_subscriptions_none_detail),
                )
            }
        },
    ) { SubscriptionsPage(state, it, names, schedules) }
}

@Composable
private fun SubscriptionsPage(
    state: AppState,
    found: List<RecurringCharge>,
    names: RecordNames,
    schedules: List<LiveScheduleSummary>,
) {
    val (active, stopped) = found.partition { !it.stopped }
    val risen = active.filter { it.priceRise != null }
    val scheduled = schedules.mapNotNullTo(mutableSetOf()) { it.payeeId }
    PageColumns(
        primary = {
            SubscriptionsHeadline(state, active)
            if (risen.isNotEmpty()) {
                SectionCard(
                    stringResource(Res.string.insights_subscriptions_price_increases),
                    stringResource(Res.string.insights_subscriptions_price_increases_detail),
                ) {
                    ChargeRows(state, risen, names) { priceRiseDetail(state, it).resolve() }
                }
            }
            if (active.isNotEmpty()) {
                SectionCard(
                    stringResource(Res.string.insights_subscriptions_active_title),
                    stringResource(Res.string.insights_subscriptions_active_detail),
                ) {
                    ChargeRows(state, active, names) { charge ->
                        listOfNotNull(
                            cadenceLabel(charge.cadence),
                            stringResource(Res.string.insights_subscriptions_next_around, formatLiveDate(charge.nextDate)),
                            stringResource(Res.string.insights_subscriptions_scheduled).takeIf { charge.payeeId in scheduled },
                        ).joinToString(" · ")
                    }
                }
            }
        },
        secondary = {
            if (stopped.isNotEmpty()) {
                SectionCard(
                    stringResource(Res.string.insights_subscriptions_stopped),
                    stringResource(Res.string.insights_subscriptions_stopped_detail),
                ) {
                    ChargeRows(state, stopped, names) {
                        stringResource(Res.string.insights_subscriptions_last_charged, formatLiveDate(it.lastDate))
                    }
                }
            }
            Text(
                stringResource(Res.string.insights_subscriptions_note),
                color = tandemPalette.muted,
                fontSize = TandemTypography.label,
            )
        },
    )
}

@Composable
private fun SubscriptionsHeadline(
    state: AppState,
    active: List<RecurringCharge>,
) {
    val palette = tandemPalette
    val monthly = active.sumOf { it.monthlyMinor }
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.extraSmall)) {
        Text(stringResource(Res.string.insights_subscriptions_monthly), color = palette.muted, fontSize = TandemTypography.body)
        Text(
            state.maskedCurrency(monthly),
            color = palette.text,
            fontSize = TandemTypography.heroTitle,
            fontWeight = FontWeight.SemiBold,
            fontFamily = tandemAlloFamily(),
        )
        Text(
            pluralStringResource(Res.plurals.insights_subscriptions_active, active.size, active.size, state.maskedCurrency(monthly * 12)),
            color = palette.muted,
            fontSize = TandemTypography.compactBody,
        )
    }
}

@Composable
private fun ChargeRows(
    state: AppState,
    charges: List<RecurringCharge>,
    names: RecordNames,
    detail: @Composable (RecurringCharge) -> String,
) {
    charges.forEachIndexed { index, charge ->
        if (index > 0) DividerLine()
        val name = names.payees[charge.payeeId] ?: stringResource(Res.string.sync_value_unknown_payee)
        ListRow(
            name,
            detail(charge),
            state.maskedCurrency(charge.amountMinor),
            leading = RowLeading.Payee(name),
            options = ListRowOptions(showChevron = false),
        )
    }
}

/** How much more a subscription costs now, such as "Up from $15.49 · +16% · +$30.00 a year". */
internal fun priceRiseDetail(
    state: AppState,
    charge: RecurringCharge,
): UiText {
    val rise = charge.priceRise ?: return "".asUiText()
    if (state.privacyModeEnabled) return uiText(Res.string.insights_subscriptions_up_percent, rise.percent)
    val yearly = (rise.toMinor - rise.fromMinor) * charge.cadence.perYear
    return uiText(
        Res.string.insights_subscriptions_price_rise,
        state.maskedCurrency(rise.fromMinor),
        rise.percent,
        state.maskedCurrency(yearly),
    )
}

@Composable
private fun cadenceLabel(cadence: Cadence) =
    when (cadence) {
        Cadence.WEEKLY -> stringResource(Res.string.backup_interval_weekly)
        Cadence.MONTHLY -> stringResource(Res.string.shared_bills_every_month)
        Cadence.QUARTERLY -> stringResource(Res.string.shared_bills_every_3_months)
        Cadence.YEARLY -> stringResource(Res.string.shared_bills_yearly)
    }
