package app.tandemforactual.ui.feature.reports

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.data.store.SummaryCard
import app.tandemforactual.data.store.SummaryCardMeta
import app.tandemforactual.data.store.SummaryKind
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h891dp")
class SummaryCardViewTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aFixedSizeStillAppliesWhenAmountsAreHidden() {
        val normalHeight = hiddenAmountHeight(null)
        val fixedHeight = hiddenAmountHeight(56.0)

        assertTrue(fixedHeight > normalHeight, "the fixed number size is kept behind the privacy mask")
    }

    private fun hiddenAmountHeight(fontSize: Double?): Float {
        val meta =
            SummaryCardMeta(
                SummaryKind.SUM,
                JsonObject(emptyMap()),
                JsonArray(emptyList()),
                null,
                JsonArray(emptyList()),
                null,
                false,
                fontSize,
            )
        val card = BudgetDashboardCard("summary", "summary-card", "Summary", null, 1, null, null, meta, null, null, null, null)
        val result = SummaryCard(meta, "2026-03", "2026-03", 123_456.0, emptySet())

        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SummaryCardView(card, result, null, hideAmounts = true)
            }
        }
        composeTestRule.waitForIdle()
        return composeTestRule
            .onNodeWithContentDescription("Amount hidden")
            .fetchSemanticsNode()
            .boundsInRoot
            .height
    }
}
