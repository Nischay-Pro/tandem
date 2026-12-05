package app.tandemforactual.ui.app.routes

import androidx.compose.runtime.Composable
import app.tandemforactual.ui.app.AppMenuItem
import app.tandemforactual.ui.app.MenuEntry
import app.tandemforactual.ui.app.ScreenContext
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.feature.tags.TagsScreen
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.menu_tags
import app.tandemforactual.ui.generated.resources.menu_tags_hint
import com.composables.icons.lucide.Hash
import com.composables.icons.lucide.Lucide

/** Screens for the tags routes. */
internal val tagsScreens: Map<AppRoute, @Composable (ScreenContext) -> Unit> =
    mapOf(
        AppRoute.TAGS to
            @Composable { ctx ->
                with(ctx) {
                    TagsScreen(state, navigation, mobileSession)
                }
            },
    )

/** This feature's entries in the full-screen menu. */
internal val tagsMenu: List<MenuEntry> =
    listOf(
        MenuEntry(105) { ctx ->
            with(ctx) {
                AppMenuItem(Lucide.Hash, uiText(Res.string.menu_tags), uiText(Res.string.menu_tags_hint)) { open(AppRoute.TAGS) }
            }
        },
    )
