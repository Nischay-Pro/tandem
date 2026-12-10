@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.routes

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.app.AppMenuItem
import app.tandemforactual.ui.app.MenuEntry
import app.tandemforactual.ui.app.ScreenContext
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.feature.transactions.orders.RetailOrdersScreen
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.account_kind_other
import app.tandemforactual.ui.generated.resources.accounts_uncategorized
import app.tandemforactual.ui.generated.resources.menu_retail_orders
import app.tandemforactual.ui.generated.resources.menu_retail_orders_hint
import app.tandemforactual.ui.generated.resources.selector_recent
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PackageCheck
import org.jetbrains.compose.resources.stringResource

/** Screens for the retail order matching route. */
internal val retailOrdersScreens: Map<AppRoute, @Composable (ScreenContext) -> Unit> =
    mapOf(AppRoute.RETAIL_ORDERS to @Composable { ctx -> RetailOrders(ctx) })

@Composable
private fun RetailOrders(ctx: ScreenContext) {
    val labels =
        CategoryPickerLabels(
            uncategorized = stringResource(Res.string.accounts_uncategorized),
            recent = stringResource(Res.string.selector_recent),
            other = stringResource(Res.string.account_kind_other),
        )
    with(ctx) {
        RetailOrdersScreen(state, mobileSession, liveTransactions) {
            categoryPickerModel(
                state.selectedBudgetId.isNotBlank(),
                income = false,
                liveBudgetMonth,
                mobileSession.categoryRecords,
                mobileSession.categoryGroupRecords,
                liveTransactions,
                labels,
            )
        }
    }
}

/** This feature's entry in the full-screen menu, next to receipt scanning. */
internal val retailOrdersMenu: List<MenuEntry> =
    listOf(
        MenuEntry(25) { ctx ->
            with(ctx) {
                AppMenuItem(
                    Lucide.PackageCheck,
                    uiText(Res.string.menu_retail_orders),
                    uiText(Res.string.menu_retail_orders_hint),
                ) { open(AppRoute.RETAIL_ORDERS) }
            }
        },
    )
