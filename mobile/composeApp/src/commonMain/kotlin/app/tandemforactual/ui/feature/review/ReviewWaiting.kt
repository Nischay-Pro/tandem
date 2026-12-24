@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.review

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.design.feedback.TandemLoadingIndicator
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.tandemPalette

/** The window grows in steps, so each skip does not restart the query. */
private const val REVIEW_WINDOW_STEP = 100

/** How many transactions wait for review: the session counts them all, [read] is only the newest few. */
internal fun TandemMobileSession.waitingToReview(read: List<TransactionItem>): Int = maxOf(uncategorizedCount, read.size)

/** How many are left to review: the queue plus the ones beyond what the session has read. */
internal fun TandemMobileSession.pendingReview(
    queue: ReviewQueue,
    shown: Int,
): Int = queue.pending.size + (uncategorizedCount - shown).coerceAtLeast(0)

/** Whether the queue is empty only between two windows, because more wait than the session has read so far. */
internal fun TandemMobileSession.readingNextWindow(
    queue: ReviewQueue,
    shown: Int,
): Boolean = queue.current == null && uncategorizedCount > maxOf(uncategorizedTransactionRecords.size, shown)

/** Keeps the session reading past the skipped cards while the review is open, and back to the newest few when it closes. */
@Composable
internal fun ReviewWindowEffects(
    mobileSession: TandemMobileSession,
    skipped: Int,
    shown: Int,
) {
    SideEffect {
        val unshown = (mobileSession.uncategorizedTransactionRecords.size - shown).coerceAtLeast(0)
        val wanted = (skipped + unshown + REVIEW_WINDOW_STEP - 1) / REVIEW_WINDOW_STEP * REVIEW_WINDOW_STEP
        mobileSession.reviewSkipped = maxOf(mobileSession.reviewSkipped, wanted)
    }
    DisposableEffect(Unit) { onDispose { mobileSession.reviewSkipped = 0 } }
}

/** The quiet wait between two windows of the review, while the next cards are read. */
@Composable
internal fun ReviewReading() {
    Box(Modifier.fillMaxWidth().padding(top = TandemSpacing.extraLarge), contentAlignment = Alignment.Center) {
        TandemLoadingIndicator(Modifier.size(32.dp), tandemPalette.accent, 3.dp)
    }
}
