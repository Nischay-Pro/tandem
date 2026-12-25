package app.tandemforactual.ui.app.shell

import app.tandemforactual.ui.app.QuickActionEvents
import app.tandemforactual.ui.app.resetQuickActionEvents
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.MoveMoneyRequest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MoveMoneyTargetTest {
    @BeforeTest
    @AfterTest
    fun reset() = resetQuickActionEvents()

    @Test
    fun aMoveMoneyLinkOpensTheSourceCategoryWithTheSheetReady() {
        val state = AppState()
        QuickActionEvents.openLink("app.tandemforactual://open/move-money?from=fun&to=car&amount=12.5")
        QuickActionEvents.consumeDestination()
        assertEquals(AppRoute.CATEGORY_DETAIL, moveMoneyTarget(state))
        assertEquals("fun", state.selectedCategoryId)
        assertEquals(MoveMoneyRequest(0L, "fun", "car", 1_250L), state.categoryMoveMoneyRequest)
    }

    @Test
    fun aLinkNamingOnlyTheDestinationOpensIt() {
        val state = AppState()
        QuickActionEvents.openLink("app.tandemforactual://open/move-money?to=car")
        QuickActionEvents.consumeDestination()
        assertEquals(AppRoute.CATEGORY_DETAIL, moveMoneyTarget(state))
        assertEquals("car", state.selectedCategoryId)
        assertEquals(MoveMoneyRequest(0L, null, "car", null), state.categoryMoveMoneyRequest)
    }

    @Test
    fun aLinkWithoutCategoriesOpensTheBudget() {
        val state = AppState()
        assertEquals(AppRoute.BUDGET, moveMoneyTarget(state))
        assertNull(state.categoryMoveMoneyRequest)
    }
}
