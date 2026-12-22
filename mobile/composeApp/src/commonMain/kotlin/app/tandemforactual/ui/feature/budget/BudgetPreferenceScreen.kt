@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.tandemforactual.data.planning.currencyInfo
import app.tandemforactual.ui.core.TRACKING_BUDGET_TYPE
import app.tandemforactual.ui.core.format.flagCode
import app.tandemforactual.ui.core.format.formatFirstWeekday
import app.tandemforactual.ui.core.format.platformCurrencyCode
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.session.SyncNetwork
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.buttons.SegmentedSelector
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.AnimatedErrorMessage
import app.tandemforactual.ui.design.templates.InfoBubble
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.budget_pref_available_amounts
import app.tandemforactual.ui.generated.resources.budget_pref_available_amounts_detail
import app.tandemforactual.ui.generated.resources.budget_pref_background_sync_unavailable
import app.tandemforactual.ui.generated.resources.budget_pref_currency
import app.tandemforactual.ui.generated.resources.budget_pref_currency_none
import app.tandemforactual.ui.generated.resources.budget_pref_device_locale_fallback
import app.tandemforactual.ui.generated.resources.budget_pref_follows_device_locale
import app.tandemforactual.ui.generated.resources.budget_pref_from_actual
import app.tandemforactual.ui.generated.resources.budget_pref_number_format
import app.tandemforactual.ui.generated.resources.budget_pref_per_category
import app.tandemforactual.ui.generated.resources.budget_pref_planning
import app.tandemforactual.ui.generated.resources.budget_pref_remaining_amounts
import app.tandemforactual.ui.generated.resources.budget_pref_rollover_detail
import app.tandemforactual.ui.generated.resources.budget_pref_rollover_envelope_note
import app.tandemforactual.ui.generated.resources.budget_pref_rollover_tracking_note
import app.tandemforactual.ui.generated.resources.budget_pref_selected_actual_budget
import app.tandemforactual.ui.generated.resources.budget_pref_start_of_week
import app.tandemforactual.ui.generated.resources.budget_pref_sync_center_detail
import app.tandemforactual.ui.generated.resources.budget_pref_sync_on_open
import app.tandemforactual.ui.generated.resources.budget_pref_sync_on_open_detail
import app.tandemforactual.ui.generated.resources.budget_pref_sync_over
import app.tandemforactual.ui.generated.resources.budget_pref_sync_over_detail
import app.tandemforactual.ui.generated.resources.budget_pref_uses_actual
import app.tandemforactual.ui.generated.resources.budget_pref_when_to_sync
import app.tandemforactual.ui.generated.resources.budget_rollover_balance
import app.tandemforactual.ui.generated.resources.budget_rollover_overspending
import app.tandemforactual.ui.generated.resources.budget_sync_locked_title
import app.tandemforactual.ui.generated.resources.budget_sync_stopped
import app.tandemforactual.ui.generated.resources.menu_sync_center
import app.tandemforactual.ui.generated.resources.setup_about_every_six_hours_even
import com.composables.icons.lucide.CalendarDays
import com.composables.icons.lucide.CloudSync
import com.composables.icons.lucide.Coins
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Repeat
import com.composables.icons.lucide.WalletCards
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun BudgetPreferencesScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val isTrackingBudget = state.budgetDisplaySettings?.budgetType == TRACKING_BUDGET_TYPE
    PageColumn {
        NumberFormatSection(state, mobileSession)
        if (state.selectedBudgetId.isNotBlank()) BudgetTypeSection(state, mobileSession)
        SectionCard(stringResource(Res.string.budget_pref_planning)) {
            ListRow(
                stringResource(
                    if (isTrackingBudget) Res.string.budget_pref_remaining_amounts else Res.string.budget_pref_available_amounts,
                ),
                stringResource(Res.string.budget_pref_available_amounts_detail),
                stringResource(Res.string.budget_pref_from_actual),
                leading = RowLeading.Icon(Lucide.WalletCards),
            )
            DividerLine()
            ListRow(
                stringResource(if (isTrackingBudget) Res.string.budget_rollover_balance else Res.string.budget_rollover_overspending),
                stringResource(Res.string.budget_pref_rollover_detail),
                stringResource(Res.string.budget_pref_per_category),
                leading = RowLeading.Icon(Lucide.Repeat),
            )
        }
        InlineMessage(
            if (isTrackingBudget) {
                stringResource(Res.string.budget_pref_rollover_tracking_note)
            } else {
                stringResource(Res.string.budget_pref_rollover_envelope_note)
            },
            InlineMessageKind.INFO,
        )
        if (state.selectedBudgetId.isNotBlank()) WhatCountsSections(state, mobileSession)
    }
}

@Composable
private fun NumberFormatSection(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val currencyCode = state.budgetDisplaySettings?.currencyCode ?: platformCurrencyCode()
    SectionCard(
        stringResource(Res.string.budget_pref_number_format),
        stringResource(
            if (state.budgetDisplaySettings != null) {
                Res.string.budget_pref_uses_actual
            } else {
                Res.string.budget_pref_device_locale_fallback
            },
        ),
    ) {
        ListRow(
            stringResource(Res.string.budget_pref_currency),
            stringResource(
                if (mobileSession.budgetDisplaySettings != null) {
                    Res.string.budget_pref_selected_actual_budget
                } else {
                    Res.string.budget_pref_follows_device_locale
                },
            ),
            currencyCode.ifEmpty { stringResource(Res.string.budget_pref_currency_none) },
            leading = RowLeading.Flag(currencyInfo(currencyCode).flagCode, Lucide.Coins),
        )
        DividerLine()
        ListRow(
            stringResource(Res.string.budget_pref_start_of_week),
            stringResource(Res.string.budget_pref_follows_device_locale),
            formatFirstWeekday(),
            leading = RowLeading.Icon(Lucide.CalendarDays),
        )
    }
}

@Composable
internal fun SyncPreferencesScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
    navigation: AppNavigation,
    backgroundSyncSupported: Boolean,
) {
    PageColumn {
        SectionCard(stringResource(Res.string.budget_pref_when_to_sync)) {
            ToggleRow(
                stringResource(Res.string.budget_pref_sync_on_open),
                stringResource(Res.string.budget_pref_sync_on_open_detail),
                state.syncOnOpen,
            ) { state.syncOnOpen = it }
            if (backgroundSyncSupported && state.selectedBudgetEncrypted) {
                DividerLine()
                EncryptedBackgroundSyncToggle(state)
            } else if (backgroundSyncSupported) {
                DividerLine()
                ToggleRow(
                    stringResource(Res.string.budget_sync_locked_title),
                    stringResource(Res.string.setup_about_every_six_hours_even),
                    state.backgroundSyncEnabled,
                ) { state.backgroundSyncEnabled = it }
            } else {
                InfoBubble(stringResource(Res.string.budget_pref_background_sync_unavailable))
            }
        }
        AnimatedReveal(state.backgroundSyncStopped) {
            InlineMessage(stringResource(Res.string.budget_sync_stopped), InlineMessageKind.WARNING)
        }
        SectionCard(
            stringResource(Res.string.budget_pref_sync_over),
            stringResource(Res.string.budget_pref_sync_over_detail),
        ) {
            Column(Modifier.padding(TandemSpacing.large)) {
                SyncNetworkChoices(state.syncNetwork) { state.syncNetwork = it }
            }
        }
        PlanningSyncChoices(state, mobileSession.planning.syncStatus)
        SurfaceCard {
            ListRow(
                stringResource(Res.string.menu_sync_center),
                stringResource(Res.string.budget_pref_sync_center_detail),
                leading = RowLeading.Icon(Lucide.CloudSync),
                onClick = { navigation.open(AppRoute.SYNC_CENTER) },
            )
        }
        AnimatedErrorMessage(mobileSession.syncError?.resolve())
    }
}

@Composable
internal fun SyncNetworkChoices(
    selected: SyncNetwork,
    onSelect: (SyncNetwork) -> Unit,
) {
    val order = listOf(SyncNetwork.MOBILE_DATA, SyncNetwork.WIFI, SyncNetwork.ANY)
    Column(verticalArrangement = Arrangement.spacedBy(TandemSpacing.small)) {
        SegmentedSelector(order.map { stringResource(it.shortLabel) to (it == selected) }) { onSelect(order[it]) }
        Text(stringResource(selected.detail), color = tandemPalette.muted, fontSize = TandemTypography.caption)
    }
}
