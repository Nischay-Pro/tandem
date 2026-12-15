package app.tandemforactual.ui.app.shell

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.ui.core.SCREEN_READER_ACTION_NOTICE_MILLIS
import app.tandemforactual.ui.core.SCREEN_READER_NOTICE_MILLIS
import app.tandemforactual.ui.core.UNDO_ACTION_NOTICE_MILLIS
import app.tandemforactual.ui.core.UNDO_NOTICE_MILLIS
import app.tandemforactual.ui.core.UNDO_NOTICE_STACK_LIMIT
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.UndoNotice
import app.tandemforactual.ui.core.session.readOnlyNotice
import app.tandemforactual.ui.core.session.setReadOnlyMode
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.read_only_change_not_saved
import app.tandemforactual.ui.generated.resources.session_undo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UndoNoticeTimingTest {
    private val message = uiText(Res.string.session_undo)

    @Test
    fun noticesThatCanUndoStayLonger() {
        val withUndo = UndoNotice(1, message, "budget-1", emptySet(), undo = {})
        val withDeletes = UndoNotice(2, message, "budget-1", setOf("transaction-1"))
        val plain = UndoNotice(3, message, "budget-1", emptySet())

        assertEquals(UNDO_ACTION_NOTICE_MILLIS, undoNoticeBaseMillis(withUndo))
        assertEquals(UNDO_ACTION_NOTICE_MILLIS, undoNoticeBaseMillis(withDeletes))
        assertEquals(UNDO_NOTICE_MILLIS, undoNoticeBaseMillis(plain))
        assertEquals(UNDO_NOTICE_MILLIS, undoNoticeBaseMillis(readOnlyNotice(4, ReadOnlyReason.LOCKED)))
        assertEquals(2_500L, UNDO_NOTICE_MILLIS)
        assertEquals(3_000L, UNDO_ACTION_NOTICE_MILLIS)
    }

    @Test
    fun screenReaderUsersGetAtLeastTheirMinimum() {
        assertEquals(UNDO_NOTICE_MILLIS, noticeTimeoutMillis(UNDO_NOTICE_MILLIS, hasAction = false, screenReader = false))
        assertEquals(UNDO_ACTION_NOTICE_MILLIS, noticeTimeoutMillis(UNDO_ACTION_NOTICE_MILLIS, hasAction = true, screenReader = false))
        assertEquals(SCREEN_READER_NOTICE_MILLIS, noticeTimeoutMillis(UNDO_NOTICE_MILLIS, hasAction = false, screenReader = true))
        val withAction = noticeTimeoutMillis(UNDO_ACTION_NOTICE_MILLIS, hasAction = true, screenReader = true)
        assertEquals(SCREEN_READER_ACTION_NOTICE_MILLIS, withAction)
        assertEquals(5_000L, SCREEN_READER_NOTICE_MILLIS)
        assertEquals(10_000L, SCREEN_READER_ACTION_NOTICE_MILLIS)
    }

    @Test
    fun aLongerPlatformRecommendationWins() {
        assertEquals(7_000L, noticeTimeoutMillis(7_000L, hasAction = false, screenReader = false))
        assertEquals(7_000L, noticeTimeoutMillis(7_000L, hasAction = false, screenReader = true))
        assertEquals(60_000L, noticeTimeoutMillis(60_000L, hasAction = true, screenReader = true))
        assertEquals(Long.MAX_VALUE, noticeTimeoutMillis(Long.MAX_VALUE, hasAction = true, screenReader = true))
    }

    @Test
    fun newNoticesStackInFrontAndTheOldestDropsOut() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        val transactions = session.transactions
        val messages = listOf("First", "Second", "Third", "Fourth").map { it.asUiText() }
        messages.forEach { transactions.showNotice(it, "budget-1", InlineMessageKind.INFO) }

        assertEquals(UNDO_NOTICE_STACK_LIMIT, transactions.undoNotices.size)
        assertEquals(messages.drop(1), transactions.undoNotices.map { it.message })
        assertEquals(messages.last(), transactions.undoNotice?.message)

        transactions.dismissUndoNotice(transactions.undoNotice!!.id)
        assertEquals(messages[2], transactions.undoNotice?.message)

        transactions.dismissUndoNotice(transactions.undoNotices.first().id)
        assertEquals(listOf(messages[2]), transactions.undoNotices.map { it.message })
    }

    @Test
    fun undoingANoticeBehindTheFrontOneLeavesTheOthers(): Unit =
        runBlocking {
            val session = TandemMobileSession(TandemApiClient(), null, { 0L })
            var undone = false
            session.transactions.showUndoNotice(message, "budget-1") { undone = true }
            val behind = session.transactions.undoNotice!!
            session.transactions.showNotice("Saved".asUiText(), "budget-1", InlineMessageKind.SUCCESS)

            session.transactions.runUndo(behind)

            assertTrue(undone)
            assertEquals(listOf("Saved".asUiText()), session.transactions.undoNotices.map { it.message })
        }

    @Test
    fun undoRunsWhenTheBudgetCanBeEdited(): Unit =
        runBlocking {
            val session = TandemMobileSession(TandemApiClient(), null, { 0L })
            var undone = false
            session.transactions.showUndoNotice(message, "budget-1") { undone = true }

            session.transactions.runUndo(session.transactions.undoNotice!!)

            assertTrue(undone)
            assertNull(session.transactions.undoNotice)
        }

    @Test
    fun undoIsRefusedWhileReadOnly(): Unit =
        runBlocking {
            val session = TandemMobileSession(TandemApiClient(), null, { 0L })
            var undone = false
            session.transactions.showUndoNotice(message, "budget-1") { undone = true }
            val notice = session.transactions.undoNotice!!
            session.setReadOnlyMode(enabled = true)

            session.transactions.runUndo(notice)

            assertFalse(undone)
            assertEquals(uiText(Res.string.read_only_change_not_saved), session.transactions.undoNotice?.message)
            assertEquals(AppRoute.SECURITY_PRIVACY, session.transactions.undoNotice?.openRoute)
        }
}
