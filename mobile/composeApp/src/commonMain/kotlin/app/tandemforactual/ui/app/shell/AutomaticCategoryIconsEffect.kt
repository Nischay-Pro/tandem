@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.ui.core.state.automaticCategoryIcons
import app.tandemforactual.ui.core.state.categoryIconChoice

/** Works out each category's automatic icon again whenever categories or hand-picked icons change. */
@Composable
internal fun AutomaticCategoryIconsEffect(ctx: ShellContext) {
    val state = ctx.state
    val categoryRecords = ctx.mobileSession.categoryRecords
    LaunchedEffect(categoryRecords, state.categoryIconOverrides) {
        state.automaticCategoryIcons = automaticCategoryIcons(categoryRecords, state::categoryIconChoice)
    }
}
