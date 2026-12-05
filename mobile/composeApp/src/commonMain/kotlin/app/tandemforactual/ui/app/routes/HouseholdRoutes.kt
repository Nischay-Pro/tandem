package app.tandemforactual.ui.app.routes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.app.AppMenuItem
import app.tandemforactual.ui.app.MenuEntry
import app.tandemforactual.ui.app.ScreenContext
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.feature.household.HouseholdScreen
import app.tandemforactual.ui.feature.household.HouseholdSetupScreen
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.menu_household
import app.tandemforactual.ui.generated.resources.menu_household_hint
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Users

/** Screens for the household routes. */
internal val householdScreens: Map<AppRoute, @Composable (ScreenContext) -> Unit> =
    mapOf(
        AppRoute.HOUSEHOLD to
            @Composable { ctx ->
                with(ctx) {
                    HouseholdScreen(state, mobileSession, deviceName) { navigation.open(AppRoute.HOUSEHOLD_SETUP) }
                }
            },
        AppRoute.HOUSEHOLD_SETUP to
            @Composable { ctx ->
                with(ctx) {
                    HouseholdSetupScreen(state, mobileSession, navigation, liveAccounts, liveBudgetMonth?.groups.orEmpty())
                }
            },
    )

/** This feature's entries in the full-screen menu. */
internal val householdMenu: List<MenuEntry> =
    listOf(
        MenuEntry(250) { ctx ->
            with(ctx) {
                AppMenuItem(
                    Lucide.Users,
                    uiText(Res.string.menu_household),
                    uiText(Res.string.menu_household_hint),
                ) { open(AppRoute.HOUSEHOLD) }
            }
        },
    )
