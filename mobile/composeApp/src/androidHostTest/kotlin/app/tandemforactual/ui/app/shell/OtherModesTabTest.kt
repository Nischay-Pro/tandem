package app.tandemforactual.ui.app.shell

import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.InterfaceMode
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OtherModesTabTest {
    private fun stack(vararg routes: AppRoute) = routes.mapIndexed { index, route -> AppRouteEntry(route, index.toLong() + 1) }

    @Test
    fun reportsOpenedFromTheMenuInSimpleModeHighlightsNoTab() {
        assertTrue(stack(AppRoute.ACTIVITY, AppRoute.REPORTS).showsOtherModesTab(InterfaceMode.MINIMAL))
        assertTrue(stack(AppRoute.ACTIVITY, AppRoute.REPORTS, AppRoute.CUSTOM_REPORTS).showsOtherModesTab(InterfaceMode.MINIMAL))
    }

    @Test
    fun tabsAndTheirOwnPagesKeepTheirHighlight() {
        assertFalse(stack(AppRoute.ACTIVITY).showsOtherModesTab(InterfaceMode.MINIMAL))
        assertFalse(stack(AppRoute.ACTIVITY, AppRoute.CUSTOM_REPORTS).showsOtherModesTab(InterfaceMode.MINIMAL))
        assertFalse(stack(AppRoute.HOME, AppRoute.REPORTS).showsOtherModesTab(InterfaceMode.ADVANCED))
    }
}
