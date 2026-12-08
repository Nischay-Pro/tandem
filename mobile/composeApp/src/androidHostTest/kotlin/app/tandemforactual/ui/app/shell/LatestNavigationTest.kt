package app.tandemforactual.ui.app.shell

import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

class LatestNavigationTest {
    @Test
    fun everyActionGoesThroughTheNewestNavigation() {
        val calls = mutableListOf<String>()

        fun recording(name: String): AppNavigation =
            AppNavigation(
                open = { calls += "$name open $it" },
                openSchedule = {
                    calls += "$name schedule $it"
                    true
                },
                reset = { calls += "$name reset $it" },
                replaceTop = { calls += "$name replaceTop $it" },
                newTransaction = { calls += "$name new $it" },
                selectTab = { calls += "$name tab $it" },
                back = { calls += "$name back" },
                backToList = { calls += "$name backToList" },
                selectTabRoot = { calls += "$name tabRoot $it" },
            )

        var current = recording("first")
        val navigation = latestNavigation { current }
        navigation.open(AppRoute.REPORTS)
        current = recording("second")
        navigation.open(AppRoute.BUDGET)
        assertTrue(navigation.openSchedule("s1"))
        navigation.reset(AppRoute.HOME)
        navigation.replaceTop(AppRoute.SCHEDULES)
        navigation.newTransaction("a1")
        navigation.selectTab(AppRoute.ACTIVITY)
        navigation.back()
        navigation.backToList()
        navigation.selectTabRoot(AppRoute.ACCOUNTS)
        assertEquals(
            listOf(
                "first open REPORTS",
                "second open BUDGET",
                "second schedule s1",
                "second reset HOME",
                "second replaceTop SCHEDULES",
                "second new a1",
                "second tab ACTIVITY",
                "second back",
                "second backToList",
                "second tabRoot ACCOUNTS",
            ),
            calls,
        )
    }
}
