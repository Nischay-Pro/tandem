package app.tandemforactual.ui

import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppTabSelection
import app.tandemforactual.ui.core.state.decodeAppTabBackStacks
import app.tandemforactual.ui.core.state.encodeAppTabBackStacks
import app.tandemforactual.ui.core.state.isBudgetFlowRoute
import app.tandemforactual.ui.core.state.selectAppTabNavigation
import app.tandemforactual.ui.core.state.selectAppTabRootNavigation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TabBackStackBudgetFlowTest {
    private var nextId = 100L

    private fun newEntry(route: AppRoute) = AppRouteEntry(route, nextId++)

    private fun select(
        stack: List<AppRouteEntry>,
        saved: String,
        tab: AppRoute,
    ): AppTabSelection = selectAppTabNavigation(stack, saved, tab, ::newEntry)

    private val accountsStack =
        listOf(
            AppRouteEntry(AppRoute.HOME, 1),
            AppRouteEntry(AppRoute.ACCOUNTS, 2),
            AppRouteEntry(AppRoute.ACCOUNT_DETAIL, 3),
        )

    private val switchFromActivity =
        listOf(
            AppRouteEntry(AppRoute.HOME, 4),
            AppRouteEntry(AppRoute.ACTIVITY, 5),
            AppRouteEntry(AppRoute.SWITCH_BUDGET, 6),
            AppRouteEntry(AppRoute.FIRST_SYNC, 7),
        )

    @Test
    fun switchingAndSetupPagesAreBudgetFlowRoutes() {
        assertTrue(AppRoute.SWITCH_BUDGET.isBudgetFlowRoute())
        assertTrue(AppRoute.FIRST_SYNC.isBudgetFlowRoute())
        assertTrue(AppRoute.SETUP_COMPLETE.isBudgetFlowRoute())
        assertFalse(AppRoute.HOME.isBudgetFlowRoute())
        assertFalse(AppRoute.ACCOUNT_DETAIL.isBudgetFlowRoute())
    }

    @Test
    fun finishingFirstSyncAfterASwitchResetsEveryTab() {
        val saved = encodeAppTabBackStacks(mapOf(AppRoute.ACCOUNTS to accountsStack))

        val home = select(switchFromActivity, saved, AppRoute.HOME)
        val activity = select(home.backStack, home.savedTabBackStacks, AppRoute.ACTIVITY)
        val accounts = select(activity.backStack, activity.savedTabBackStacks, AppRoute.ACCOUNTS)

        assertEquals(listOf(AppRoute.HOME), home.backStack.map { it.route })
        assertEquals("", home.savedTabBackStacks)
        assertEquals(listOf(AppRoute.HOME, AppRoute.ACTIVITY), activity.backStack.map { it.route })
        assertEquals(listOf(AppRoute.HOME, AppRoute.ACCOUNTS), accounts.backStack.map { it.route })
    }

    @Test
    fun aSecondSwitchFromHomeDoesNotBringBackTheFirstOne() {
        val first = select(switchFromActivity, "", AppRoute.HOME)
        val secondSwitch =
            first.backStack +
                listOf(AppRouteEntry(AppRoute.SWITCH_BUDGET, 20), AppRouteEntry(AppRoute.FIRST_SYNC, 21))

        val home = select(secondSwitch, first.savedTabBackStacks, AppRoute.HOME)
        val activity = select(home.backStack, home.savedTabBackStacks, AppRoute.ACTIVITY)

        assertEquals(listOf(AppRoute.HOME), home.backStack.map { it.route })
        assertEquals(listOf(AppRoute.HOME, AppRoute.ACTIVITY), activity.backStack.map { it.route })
    }

    @Test
    fun openingATabRootFromABudgetFlowDropsEverySavedStack() {
        val saved = encodeAppTabBackStacks(mapOf(AppRoute.ACCOUNTS to accountsStack))

        val settings = selectAppTabRootNavigation(switchFromActivity, saved, AppRoute.SETTINGS, ::newEntry)
        val activity = select(settings.backStack, settings.savedTabBackStacks, AppRoute.ACTIVITY)

        assertEquals(listOf(AppRoute.HOME, AppRoute.SETTINGS), settings.backStack.map { it.route })
        assertEquals("", settings.savedTabBackStacks)
        assertEquals(listOf(AppRoute.HOME, AppRoute.ACTIVITY), activity.backStack.map { it.route })
    }

    @Test
    fun aRestoredTabStackHoldingABudgetFlowPageIsDropped() {
        val saved = "ACTIVITY=4:HOME,5:ACTIVITY,6:SWITCH_BUDGET,7:FIRST_SYNC|ACCOUNTS=1:HOME,2:ACCOUNTS,3:ACCOUNT_DETAIL"

        val restored = decodeAppTabBackStacks(saved)

        assertEquals(mapOf(AppRoute.ACCOUNTS to accountsStack), restored)
    }

    @Test
    fun aRestoredStaleActivityStackOpensAtItsRoot() {
        val saved = "ACTIVITY=4:HOME,5:ACTIVITY,6:SWITCH_BUDGET,7:FIRST_SYNC"

        val activity = select(listOf(AppRouteEntry(AppRoute.HOME, 1)), saved, AppRoute.ACTIVITY)

        assertEquals(listOf(AppRoute.HOME, AppRoute.ACTIVITY), activity.backStack.map { it.route })
    }

    @Test
    fun firstLaunchSetupStillLandsOnHomeAlone() {
        val setup = listOf(AppRouteEntry(AppRoute.BUDGET_CHOOSER, 1), AppRouteEntry(AppRoute.FIRST_SYNC, 2))

        val home = select(setup, "", AppRoute.HOME)

        assertEquals(listOf(AppRoute.HOME), home.backStack.map { it.route })
        assertEquals("", home.savedTabBackStacks)
    }
}
