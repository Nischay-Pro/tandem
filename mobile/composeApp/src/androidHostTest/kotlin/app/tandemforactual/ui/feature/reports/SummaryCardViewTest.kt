package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.data.store.SummaryCard
import app.tandemforactual.data.store.SummaryCardMeta
import app.tandemforactual.data.store.SummaryKind
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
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
        val normal = cardInput(null)
        val fixed = cardInput(56.0)

        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    SummaryCardView(normal.first, normal.second, null, hideAmounts = true)
                    SummaryCardView(fixed.first, fixed.second, null, hideAmounts = true)
                }
            }
        }
        composeTestRule.waitForIdle()
        val heights =
            composeTestRule
                .onAllNodesWithContentDescription("Amount hidden")
                .fetchSemanticsNodes()
                .map { it.boundsInRoot.height }

        assertEquals(2, heights.size)
        assertTrue(heights[1] > heights[0], "the fixed number size is kept behind the privacy mask")
    }

    private fun cardInput(fontSize: Double?): Pair<BudgetDashboardCard, SummaryCard> {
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
        return card to result
    }
}
