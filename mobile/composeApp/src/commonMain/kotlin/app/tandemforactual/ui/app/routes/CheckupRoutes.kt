package app.tandemforactual.ui.app.routes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.app.AppMenuItem
import app.tandemforactual.ui.app.MenuEntry
import app.tandemforactual.ui.app.ScreenContext
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.feature.checkup.DataHealthScreen
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.menu_budget_checkup
import app.tandemforactual.ui.generated.resources.menu_budget_checkup_hint
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Stethoscope

/** Screens for the checkup routes. */
internal val checkupScreens: Map<AppRoute, @Composable (ScreenContext) -> Unit> =
    mapOf(
        AppRoute.DATA_HEALTH to
            @Composable { ctx ->
                with(ctx) {
                    DataHealthScreen(state, navigation, mobileSession, liveTransactions)
                }
            },
    )

/** This feature's entries in the full-screen menu. */
internal val checkupMenu: List<MenuEntry> =
    listOf(
        MenuEntry(180) { ctx ->
            with(ctx) {
                AppMenuItem(Lucide.Stethoscope, uiText(Res.string.menu_budget_checkup), uiText(Res.string.menu_budget_checkup_hint)) {
                    open(AppRoute.DATA_HEALTH)
                }
            }
        },
    )
