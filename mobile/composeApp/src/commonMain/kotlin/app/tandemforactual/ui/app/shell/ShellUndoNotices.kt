@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.SCREEN_READER_ACTION_NOTICE_MILLIS
import app.tandemforactual.ui.core.SCREEN_READER_NOTICE_MILLIS
import app.tandemforactual.ui.core.UNDO_ACTION_NOTICE_MILLIS
import app.tandemforactual.ui.core.UNDO_NOTICE_MILLIS
import app.tandemforactual.ui.core.format.resolve
import app.tandemforactual.ui.core.platform.screenReaderRunning
import app.tandemforactual.ui.core.session.UndoNotice
import app.tandemforactual.ui.core.session.reportUnfinishedRestore
import app.tandemforactual.ui.core.session.transactions.turnedDownNotice
import app.tandemforactual.ui.core.session.transactions.undoNoticeActionLabel
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.feedback.FeedbackMessage
import app.tandemforactual.ui.design.feedback.FeedbackMessageView
import app.tandemforactual.ui.design.feedback.FeedbackPresentation
import app.tandemforactual.ui.design.feedback.NoticeCountdownBar
import app.tandemforactual.ui.design.feedback.NoticeDeck
import app.tandemforactual.ui.design.feedback.NoticeEdge
import app.tandemforactual.ui.design.feedback.NoticeHost
import app.tandemforactual.ui.design.feedback.rememberNoticeCountdown
import app.tandemforactual.ui.design.feedback.reservesNoticeSpace
import app.tandemforactual.ui.design.feedback.swipeToDismissNotice
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.keyboardCrampsPage
import kotlinx.coroutines.launch

/**
 * The timed notices, floating as a deck: each times out on its own, and all of them wait while the deck is hovered or
 * focused. A notice for a change still being applied waits until it lands.
 */
@Composable
internal fun UndoNotices(ctx: ShellContext) {
    val notices = shellNotices(ctx).filter { it.onClose == null || ctx.pageCovered }
    LaunchedEffect(ctx.mobileSession) { ctx.mobileSession.reportUnfinishedRestore() }
    NoticeHost(visible = notices.isNotEmpty()) { ShellNoticeDeck(ctx, notices) }
}

/** The editor or a full-screen page is over the page, so a notice that stays floats over that instead. */
private val ShellContext.pageCovered get() = !contentLocked && (transactionSheetActive || fullScreenEntry != null)

/**
 * The notices that stay until closed. The page under them makes room, so they cover nothing; while the keyboard leaves
 * a short window no room for both, they wait.
 */
@Composable
internal fun StayingNotices(ctx: ShellContext) {
    val staying = shellNotices(ctx).filter { it.onClose != null && !ctx.pageCovered }
    val last = remember { LastNotices() }
    if (staying.isNotEmpty()) last.notices = staying
    val peek = TandemSpacing.small * (last.notices.size - 1).coerceAtLeast(0)
    Box(Modifier.fillMaxWidth().reservesNoticeSpace(NoticeEdge.TOP), contentAlignment = Alignment.TopCenter) {
        AnimatedReveal(visible = staying.isNotEmpty() && !keyboardCrampsPage()) {
            Box(Modifier.padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.small).padding(top = peek)) {
                ShellNoticeDeck(ctx, last.notices)
            }
        }
    }
}

private class LastNotices {
    var notices = emptyList<UndoNotice>()
}

@Composable
private fun shellNotices(ctx: ShellContext): List<UndoNotice> {
    val transactions = ctx.mobileSession.transactions
    val live by transactions.undoNoticeFlow.collectAsState()
    return listOfNotNull(transactions.turnedDownNotice(ctx.state.selectedBudgetId, ctx.mobileSession.pendingWrites)) + live
}

@Composable
private fun ShellNoticeDeck(
    ctx: ShellContext,
    notices: List<UndoNotice>,
) {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    var focused by remember { mutableStateOf(false) }
    NoticeDeck(
        notices,
        keyOf = { it.id },
        modifier =
            Modifier
                .widthIn(max = 560.dp)
                .onFocusChanged { focused = it.hasFocus }
                .hoverable(interactions),
    ) { notice, front -> UndoNoticeCard(ctx, notice, front, paused = hovered || focused) }
}

@Composable
private fun UndoNoticeCard(
    ctx: ShellContext,
    notice: UndoNotice,
    front: Boolean,
    paused: Boolean,
) {
    val transactions = ctx.mobileSession.transactions
    val actionLabel = undoNoticeActionLabel(notice)?.resolve()
    val dismiss: () -> Unit = {
        transactions.dismissUndoNotice(notice.id)
        notice.onClose?.let { ctx.coroutineScope.launch { it() } }
    }
    val waits = paused || notice.applying?.invoke() == true || notice.onClose != null
    val countdown = rememberNoticeCountdown(undoNoticeTimeoutMillis(notice, actionLabel != null), waits, dismiss)
    SurfaceCard(Modifier.swipeToDismissNotice(enabled = front, onDismiss = dismiss)) {
        Box {
            FeedbackMessageView(
                FeedbackMessage(
                    text = notice.message.resolve(),
                    kind = notice.kind,
                    title = notice.title?.resolve(),
                    detail = notice.detail?.resolve(),
                    actionLabel = actionLabel.takeIf { front },
                    onAction = {
                        val route = notice.openRoute
                        ctx.coroutineScope.launch {
                            if (route != null) {
                                notice.openWriteId?.let { ctx.state.selectedConflictOperationId = it }
                                transactions.dismissUndoNotice(notice.id)
                                ctx.navigation.open(route)
                            } else {
                                transactions.runUndo(notice)
                            }
                        }
                    },
                    onDismiss = dismiss.takeIf { front },
                ),
                FeedbackPresentation.BANNER,
            )
            if (notice.onClose == null) NoticeCountdownBar(countdown, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/** The notice's timeout, stretched to what the platform recommends for people who need longer. */
@Composable
private fun undoNoticeTimeoutMillis(
    notice: UndoNotice,
    hasAction: Boolean,
): Long {
    val base = undoNoticeBaseMillis(notice)
    val recommended =
        LocalAccessibilityManager.current?.calculateRecommendedTimeoutMillis(base, containsText = true, containsControls = hasAction)
            ?: base
    return noticeTimeoutMillis(recommended, hasAction, screenReaderRunning())
}

/** With a screen reader on, a notice stays at least long enough to hear it out and reach its button. */
internal fun noticeTimeoutMillis(
    recommendedMillis: Long,
    hasAction: Boolean,
    screenReader: Boolean,
): Long {
    if (!screenReader) return recommendedMillis
    return maxOf(recommendedMillis, if (hasAction) SCREEN_READER_ACTION_NOTICE_MILLIS else SCREEN_READER_NOTICE_MILLIS)
}

/** How long a notice stays before timing out: a little longer when it can undo, so there's time to reach the button. */
internal fun undoNoticeBaseMillis(notice: UndoNotice): Long =
    if (notice.transactionIds.isNotEmpty() || notice.deleteGroup != null ||
        notice.undo != null
    ) {
        UNDO_ACTION_NOTICE_MILLIS
    } else {
        UNDO_NOTICE_MILLIS
    }
