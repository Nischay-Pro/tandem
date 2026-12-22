package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.BudgetReorderQueueState
import app.tandemforactual.ui.core.session.QueuedBudgetReorder
import app.tandemforactual.ui.core.session.isWaitingForPassword
import app.tandemforactual.ui.core.session.withSendableBudgetFirst
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LockedBudgetQueueTest {
    @Test
    fun aLockedBudgetLetsAnotherBudgetsEditsGoFirstInTheirOwnOrder() {
        val lockedFirst = edit("locked-1", "locked", password = null)
        val lockedSecond = edit("locked-2", "locked", password = null)
        val otherLocked = edit("other-locked", "other", password = null)
        val openFirst = edit("open-1", "open", password = "secret")
        val openSecond = edit("open-2", "open", password = null, encrypted = false)
        val queue = BudgetReorderQueueState(moves = listOf(lockedFirst, otherLocked, openFirst, lockedSecond, openSecond))

        val next = queue.withSendableBudgetFirst()

        assertEquals(listOf(openFirst, openSecond, lockedFirst, otherLocked, lockedSecond), next?.moves)
    }

    @Test
    fun theQueueStaysAsItIsWhenNothingElseCanBeSent() {
        val locked = edit("locked", "locked", password = null)
        val otherLocked = edit("other", "other", password = "")
        val open = edit("open", "open", password = "secret")

        assertNull(BudgetReorderQueueState(moves = listOf(locked, otherLocked)).withSendableBudgetFirst())
        assertNull(BudgetReorderQueueState(moves = listOf(open, locked)).withSendableBudgetFirst())
        assertNull(BudgetReorderQueueState().withSendableBudgetFirst())
        assertTrue(otherLocked.isWaitingForPassword())
        assertFalse(open.isWaitingForPassword())
    }

    @Test
    fun aBudgetTheServerReplacedLetsAnotherBudgetsEditsGoFirst() {
        val replaced = edit("replaced-1", "replaced", password = null, encrypted = false)
        val replacedLater = edit("replaced-2", "replaced", password = null, encrypted = false)
        val open = edit("open", "open", password = null, encrypted = false)
        val queue = BudgetReorderQueueState(moves = listOf(replaced, open, replacedLater))

        assertEquals(listOf(open, replaced, replacedLater), queue.withSendableBudgetFirst { it == "replaced" }?.moves)
        assertNull(queue.withSendableBudgetFirst())
        assertNull(queue.withSendableBudgetFirst { true })
    }

    private fun edit(
        id: String,
        budgetId: String,
        password: String?,
        encrypted: Boolean = true,
    ) = QueuedBudgetReorder(
        budgetId = budgetId,
        scopeId = "notes",
        kind = BudgetReorderKind.SET_CATEGORY_NOTE,
        itemId = id,
        targetId = null,
        desiredOrder = emptyList(),
        encryptionPassword = password,
        requiresEncryptionPassword = encrypted,
        operationId = id,
    )
}
