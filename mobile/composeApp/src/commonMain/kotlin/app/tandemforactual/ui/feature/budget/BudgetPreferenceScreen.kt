@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.budget

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.AnimatedPreviewNote
import app.tandemforactual.ui.design.templates.InfoBubble
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.PreviewNote
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemPalette
import com.composables.icons.lucide.CloudSync
import com.composables.icons.lucide.Lucide
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun BudgetPreferencesScreen(
    state: AppState,
    mobileSession: TandemMobileSession,
) {
    val currencyCode = state.budgetDisplaySettings?.currencyCode ?: platformCurrencyCode()
    val isTrackingBudget = state.budgetDisplaySettings?.budgetType == "tracking"
    PageColumn {
        SectionCard(
            "Number format",
            if (state.budgetDisplaySettings != null) "Uses Actual budget settings" else "Device locale fallback",
        ) {
            ListRow(
                "Currency",
                if (mobileSession.budgetDisplaySettings != null) "Selected Actual budget" else "Follows the device locale",
                currencyCode,
            )
            DividerLine()
            ListRow("Start of week", "Follows the device locale", formatFirstWeekday())
        }
        if (state.selectedBudgetId.isNotBlank()) BudgetTypeSection(state, mobileSession)
        SectionCard("Planning") {
            ListRow(
                if (isTrackingBudget) "Remaining category amounts" else "Available category amounts",
                "From the Actual budget",
            )
            DividerLine()
            ListRow(
                if (isTrackingBudget) "Roll the balance into next month" else "Roll overspending into next month",
                "Turn on for a category from its page in Budget",
                "Per category",
            )
        }
        PreviewNote(
            if (isTrackingBudget) {
                "Without rollover, each month starts from its own plan. With it, a category’s leftover or overspending carries forward."
            } else {
                "Unused money always stays in its category. Overspending rollover only changes where a shortfall comes from."
            },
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
        SectionCard("When to sync") {
            ToggleRow("Sync when opening a budget", "Check for server changes when returning to a budget", state.syncOnOpen) {
                state.syncOnOpen =
                    it
            }
            if (backgroundSyncSupported && state.selectedBudgetEncrypted) {
                DividerLine()
                EncryptedBackgroundSyncToggle(state)
            } else if (backgroundSyncSupported) {
                DividerLine()
                ToggleRow(
                    "Schedule background sync",
                    "About every six hours, even when Tandem is closed",
                    state.backgroundSyncEnabled,
                ) { state.backgroundSyncEnabled = it }
            } else {
                InfoBubble("Background sync isn’t available on this device.")
            }
        }
        SectionCard("Sync over", "Automatic syncs use this. Sync now always works.") {
            Column(Modifier.padding(TandemSpacing.large)) {
                SyncNetworkChoices(state.syncNetwork) { state.syncNetwork = it }
            }
        }
        SurfaceCard {
            ListRow(
                "Sync Center",
                "Sync now, see status, and review changes",
                leading = RowLeading.Icon(Lucide.CloudSync),
                onClick = { navigation.open(AppRoute.SYNC_CENTER) },
            )
        }
        AnimatedPreviewNote(mobileSession.syncError?.resolve())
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
