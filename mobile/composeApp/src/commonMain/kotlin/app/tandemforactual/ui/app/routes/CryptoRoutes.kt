package app.tandemforactual.ui.app.routes

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.app.AppMenuItem
import app.tandemforactual.ui.app.MenuEntry
import app.tandemforactual.ui.app.ScreenContext
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.feature.accounts.crypto.CryptoHoldingsScreen
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.menu_crypto
import app.tandemforactual.ui.generated.resources.menu_crypto_hint
import com.composables.icons.lucide.Bitcoin
import com.composables.icons.lucide.Lucide

/** Screens for the crypto routes. */
internal val cryptoScreens: Map<AppRoute, @Composable (ScreenContext) -> Unit> =
    mapOf(
        AppRoute.CRYPTO_HOLDINGS to
            @Composable { ctx ->
                with(ctx) {
                    CryptoHoldingsScreen(state, mobileSession, liveAccounts, navigation)
                }
            },
    )

/** This feature's entries in the full-screen menu. */
internal val cryptoMenu: List<MenuEntry> =
    listOf(
        MenuEntry(265) { ctx ->
            with(ctx) {
                AppMenuItem(Lucide.Bitcoin, uiText(Res.string.menu_crypto), uiText(Res.string.menu_crypto_hint)) {
                    open(AppRoute.CRYPTO_HOLDINGS)
                }
            }
        },
    )
