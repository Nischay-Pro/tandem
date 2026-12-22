package app.tandemforactual.ui.app.routes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import app.tandemforactual.ui.app.AppMenuItem
import app.tandemforactual.ui.app.MenuEntry
import app.tandemforactual.ui.app.ScreenContext
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.feature.home.HomeLayoutScreen
import app.tandemforactual.ui.feature.home.HomeScreen
import app.tandemforactual.ui.feature.home.PersonalizeScreen
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.menu_personalize_home
import app.tandemforactual.ui.generated.resources.menu_personalize_home_hint
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles

/** Screens for the home routes. */
internal val homeScreens: Map<AppRoute, @Composable (ScreenContext) -> Unit> =
    mapOf(
        AppRoute.PERSONALIZE to
            @Composable { ctx ->
                with(ctx) {
                    PersonalizeScreen(state, navigation)
                }
            },
        AppRoute.HOME_LAYOUT to
            @Composable { ctx ->
                with(ctx) {
                    HomeLayoutScreen(state, navigation)
                }
            },
        AppRoute.HOME to
            @Composable { ctx ->
                with(ctx) {
                    HomeScreen(
                        state,
                        mobileSession,
                        navigation,
                        liveAccounts,
                        liveBudgetMonth,
                        currentBudgetMonth,
                        liveSchedules,
                        liveActivityTransactions,
                        liveUncategorized,
                        onSyncNow,
                    )
                }
            },
    )

/** This feature's entries in the full-screen menu. */
internal val homeMenu: List<MenuEntry> =
    listOf(
        MenuEntry(280) { ctx ->
            with(ctx) {
                AppMenuItem(Lucide.Sparkles, uiText(Res.string.menu_personalize_home), uiText(Res.string.menu_personalize_home_hint)) {
                    open(AppRoute.HOME_LAYOUT)
                }
            }
        },
    )
