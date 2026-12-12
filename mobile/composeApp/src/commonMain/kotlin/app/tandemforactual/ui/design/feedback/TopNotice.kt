@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.feedback

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.theme.TandemSpacing

/** An important notice for the whole app, such as a server feature worth turning on; [id] tells notices apart. */
internal class TopNotice(
    val id: String,
    val message: FeedbackMessage,
)

/**
 * Pins [notice] above the current screen, pushing it down rather than covering it, and slides it away once it's gone.
 * Hosts one notice at a time.
 */
@Composable
internal fun TopNoticeHost(
    notice: TopNotice?,
    modifier: Modifier = Modifier,
) {
    val last = remember { LastNotice() }
    if (notice != null) last.notice = notice
    val shown = notice ?: last.notice
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        AnimatedReveal(visible = notice != null) {
            shown?.let {
                SurfaceCard(
                    Modifier
                        .widthIn(max = TopNoticeMaxWidth)
                        .padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.small),
                ) {
                    FeedbackMessageView(it.message, FeedbackPresentation.BANNER)
                }
            }
        }
    }
}

private class LastNotice {
    var notice: TopNotice? = null
}

private val TopNoticeMaxWidth = 640.dp
