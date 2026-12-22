package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiException
import app.tandemforactual.api.client.restoreStoredSession
import app.tandemforactual.api.client.withExclusiveSession
import app.tandemforactual.data.store.hasUnresolvedWrites
import app.tandemforactual.data.store.personPrincipal
import app.tandemforactual.data.store.sharedBudgetId
import app.tandemforactual.ui.app.shell.leaveHiddenBudget
import app.tandemforactual.ui.core.IDENTITY_MISMATCH_ERROR_CODE
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PersonSignOutTest {
    @Test
    fun signingOutHidesTheBudgetsUntilTheSamePersonSignsInAgain() =
        runBlocking {
            for (locally in listOf(false, true)) {
                val rig = PeopleRig()
                rig.signIn(ANA)
                rig.saveBudget(ownerOf(ANA), withPendingWrite = true)
                rig.session.bindEncryptedBudgetDatabase("budget-2", newDatabase())
                assertTrue(rig.session.signOutHidesBudgets)
                var cleared = 0
                rig.session.onOwnerChanged = { cleared += 1 }

                if (locally) rig.session.forgetDeviceLocally() else rig.session.forgetDevice()

                assertEquals(1, cleared)
                assertEquals(1, rig.session.hiddenSignOuts)
                assertNull(rig.session.boundEncryptedBudgetId)
                assertNull(rig.credentials.read())
                assertEquals(emptyList(), rig.shownBudgets())
                assertFalse(rig.session.mayShowBudget("budget-1"))
                rig.session.loadLocalRecords("budget-1")
                assertTrue(rig.session.transactionRecords.isEmpty())
                assertNull(sharedBudgetId(rig.preferences.read() + ("selectedBudgetId" to "budget-1")))
                val reopened = PeopleRig(rig.database, rig.server)
                assertEquals(emptyList(), reopened.session.loadCachedBudgets())

                assertTrue(reopened.signIn(ANA, token = "token-ana-again"))

                assertEquals(listOf("budget-1"), reopened.shownBudgets())
                assertTrue(reopened.repository.hasUnresolvedWrites())
            }
        }

    @Test
    fun signingOutOfAPasswordServerLeavesItsBudgetsOpen() =
        runBlocking {
            val rig = PeopleRig()
            rig.server.openId = false
            rig.session.signInWithPassword(PEOPLE_SERVER, "secret", "Phone")
            rig.saveBudget(anyone, withPendingWrite = true)
            assertFalse(rig.session.signOutHidesBudgets)

            rig.session.forgetDevice()

            assertEquals(0, rig.session.hiddenSignOuts)
            assertEquals(anyone, rig.activeOwner())
            assertEquals(listOf("budget-1"), rig.session.loadCachedBudgets().map { it.budgetId })
        }

    @Test
    fun aSignInFromAnOlderVersionIsNamedBeforeItSignsOut() =
        runBlocking {
            val rig = PeopleRig(savedSession = storedSession(PEOPLE_SERVER, anyonePrincipal))
            rig.updateFromOlderVersion(withPendingWrite = true)

            rig.session.forgetDevice()

            assertEquals(ownerOf(ANA), rig.savedOwner())
            assertEquals(emptyList(), rig.shownBudgets())
        }

    @Test
    fun anExpiredSignInOrNoNetworkKeepsTheBudgetsOpen() =
        runBlocking {
            val rig = PeopleRig()
            rig.signIn(ANA)
            rig.saveBudget(ownerOf(ANA), withPendingWrite = true)
            for (expired in listOf(false, true)) {
                val reopened = PeopleRig(rig.database, savedSession = assertNotNull(rig.credentials.read()))
                reopened.server.answers = expired
                reopened.server.signInsWork = false
                reopened.session.restoreStoredSession()
                reopened.session.loadBudgets()

                assertNotNull(reopened.session.budgetError)
                assertEquals(listOf("budget-1"), reopened.session.loadCachedBudgets().map { it.budgetId })
                assertEquals("budget-1", sharedBudgetId(reopened.preferences.read() + ("selectedBudgetId" to "budget-1")))
            }
        }

    @Test
    fun aChangeWaitingItsTurnIsntSentWithSomeoneElsesSignIn() =
        runBlocking {
            val rig = PeopleRig()
            rig.signIn(ANA)
            rig.saveBudget(ownerOf(ANA), withPendingWrite = true)
            val client = rig.session.apiClient
            val busy = CompletableDeferred<Unit>()
            val running = launch(start = CoroutineStart.UNDISPATCHED) { client.withExclusiveSession { busy.await() } }
            val ben = storedSession(PEOPLE_SERVER, personPrincipal(anyonePrincipal, BEN))
            val signIn = launch(start = CoroutineStart.UNDISPATCHED) { client.restoreStoredSession(ben) }
            var sent = false
            val change =
                async(start = CoroutineStart.UNDISPATCHED) {
                    assertFailsWith<TandemApiException> { rig.session.sendAsOwner("budget-1") { sent = true } }.errorCode
                }

            busy.complete(Unit)

            assertEquals(IDENTITY_MISMATCH_ERROR_CODE, change.await())
            assertFalse(sent)
            running.join()
            signIn.join()
        }

    @Test
    fun aHiddenBudgetsPageGivesWayToChoosingOrSigningIn() =
        runBlocking {
            val opened = mutableListOf<AppRoute>()
            val navigation =
                AppNavigation(
                    open = { opened += it },
                    reset = { opened += it },
                    replaceTop = {},
                    newTransaction = {},
                    selectTab = {},
                    back = {},
                    backToList = {},
                )
            val rig = PeopleRig()
            leaveHiddenBudget(AppRoute.STARTUP, rig.session, navigation)
            leaveHiddenBudget(AppRoute.SIGN_IN, rig.session, navigation)
            assertEquals(emptyList(), opened)

            leaveHiddenBudget(AppRoute.HOME, rig.session, navigation)
            assertEquals(listOf(AppRoute.WELCOME), opened)
            opened.clear()
            rig.session.savedServers = listOf(SavedServer(SECOND_SERVER, "", "owner", emptyList()))
            leaveHiddenBudget(AppRoute.HOME, rig.session, navigation)
            assertEquals(listOf(AppRoute.WELCOME, AppRoute.SWITCH_BUDGET), opened)
            opened.clear()

            rig.signIn(ANA)
            leaveHiddenBudget(AppRoute.HOME, rig.session, navigation)
            assertEquals(listOf(AppRoute.BUDGET_CHOOSER), opened)
        }
}
