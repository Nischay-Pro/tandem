@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.review

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.TransactionItem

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
        mobileSession.reviewSkipped = maxOf(mobileSession.reviewSkipped, skipped + unshown)
    }
    DisposableEffect(Unit) { onDispose { mobileSession.reviewSkipped = 0 } }
}
