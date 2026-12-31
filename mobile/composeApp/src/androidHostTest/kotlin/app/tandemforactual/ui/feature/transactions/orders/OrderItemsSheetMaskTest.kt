package app.tandemforactual.ui.feature.transactions.orders

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.data.orders.OrderCharge
import app.tandemforactual.data.orders.OrderMatch
import app.tandemforactual.data.orders.OrderMatchKind
import app.tandemforactual.data.orders.OrderTransaction
import app.tandemforactual.data.orders.RetailCharge
import app.tandemforactual.data.orders.RetailItem
import app.tandemforactual.data.orders.RetailOrder
import app.tandemforactual.ui.app.routes.CategoryPickerModel
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h800dp")
class OrderItemsSheetMaskTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun hiddenNamesCoverEachItemsCategory() {
        val charge = RetailCharge("A", "2026-11-02", -1_599L, listOf(RetailItem("Washing powder", 1_599L)))
        val order = RetailOrder("A", "Amazon", "2026-11-02", listOf(charge), null, false, emptySet())
        val transaction = OrderTransaction("t1", "2026-11-03", -1_599L, "Amazon", "Visa", "", "p1", "c1", false)
        val match = OrderMatch(listOf(OrderCharge(order, charge)), OrderMatchKind.CONFIDENT, listOf(transaction))
        val model = CategoryPickerModel(emptyList(), emptyList(), emptyList(), emptyList())
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalMaskNames provides true) {
                    val pick = OrderPick(match, transaction, listOf("c1"))
                    OrderItemsSheet(AppState(), pick, mapOf("c1" to "Groceries"), { model }, onDismiss = {}, onConfirm = {})
                }
            }
        }

        composeTestRule.onNodeWithText("Washing powder", substring = true).assertExists()
        composeTestRule.onNodeWithText("Groceries", substring = true).assertDoesNotExist()
    }
}
