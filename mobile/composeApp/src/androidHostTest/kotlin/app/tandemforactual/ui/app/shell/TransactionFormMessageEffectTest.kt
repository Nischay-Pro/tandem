package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TransactionFormMessageEffectTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val session = TandemMobileSession(TandemApiClient(), null, { 0L })
    private val backStack = mutableStateListOf(AppRouteEntry(AppRoute.HOME, 1))
    private val old = "Saved on this device and waiting to sync.".asUiText()

    @Test
    fun aFormOpensWithoutAnOlderMessageButKeepsItsOwn() {
        session.reportTransactionWriteMessage(old)
        composeTestRule.setContent { TransactionFormMessageEffect(backStack, session) }
        composeTestRule.waitForIdle()
        assertEquals(old, session.transactionWriteMessage)

        backStack += AppRouteEntry(AppRoute.NEW_TRANSACTION, 2)
        composeTestRule.waitForIdle()
        assertNull(session.transactionWriteMessage)

        session.reportTransactionWriteMessage(old)
        backStack += AppRouteEntry(AppRoute.MANAGE_PAYEES, 3)
        composeTestRule.waitForIdle()
        backStack.removeAt(backStack.lastIndex)
        composeTestRule.waitForIdle()
        assertEquals(old, session.transactionWriteMessage)
    }

    @Test
    fun aSharedBillPaymentOpensWithoutAnOlderMessageButKeepsItsOwn() {
        backStack += AppRouteEntry(AppRoute.SHARED_BILL, 2)
        session.reportTransactionWriteMessage(old)
        composeTestRule.setContent { TransactionFormMessageEffect(backStack, session) }
        composeTestRule.waitForIdle()
        assertEquals(old, session.transactionWriteMessage)

        backStack += AppRouteEntry(AppRoute.SHARED_BILL_PAYMENT, 3)
        composeTestRule.waitForIdle()
        assertNull(session.transactionWriteMessage)

        session.reportTransactionWriteMessage(old)
        composeTestRule.waitForIdle()
        assertEquals(old, session.transactionWriteMessage)
    }
}
