@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.activity.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.design.feedback.InlineMessage
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_search_preparing
import app.tandemforactual.ui.generated.resources.activity_search_searching
import org.jetbrains.compose.resources.stringResource

/** Says what search is waiting for: the one-time preparation after an upgrade, or the search itself. */
@Composable
internal fun ActivitySearchProgress(
    mobileSession: TandemMobileSession,
    quiet: Boolean = false,
) {
    val activity = mobileSession.activity
    LaunchedEffect(Unit) { activity.searchPreparation.start() }
    if (quiet) return
    if (activity.searchPreparation.isPreparing) {
        InlineMessage(stringResource(Res.string.activity_search_preparing), InlineMessageKind.INFO)
    } else if (activity.searchWindow.isSearching) {
        InlineMessage(stringResource(Res.string.activity_search_searching), InlineMessageKind.INFO)
    }
}
