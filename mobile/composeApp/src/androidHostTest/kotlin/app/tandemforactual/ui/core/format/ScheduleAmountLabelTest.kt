package app.tandemforactual.ui.core.format

import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveScheduleSummary
import app.tandemforactual.ui.core.state.formatCurrency
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ScheduleAmountLabelTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val state = AppState()

    private fun schedule(range: Pair<Long, Long>?) =
        LiveScheduleSummary("gym", "Gym", "2026-12-01", "{}", null, null, null, null, range, "isbetween", false)

    private fun money(minor: Long) = state.formatCurrency(minor)

    @Test
    fun rangesReadInWordsWithTheSmallerPaymentFirst() {
        val ranges = listOf(-3_000L to -1_500L, -1_500L to -3_000L, 1_500L to 3_000L, -500L to 1_000L, null)
        val labels = mutableMapOf<Pair<Long, Long>?, String>()
        composeTestRule.setContent { ranges.forEach { labels[it] = schedule(it).amountLabel(state) } }
        composeTestRule.waitForIdle()

        assertEquals("${money(-1_500)} to ${money(-3_000)}", labels[-3_000L to -1_500L])
        assertEquals("${money(-1_500)} to ${money(-3_000)}", labels[-1_500L to -3_000L])
        assertEquals("+${money(1_500)} to +${money(3_000)}", labels[1_500L to 3_000L])
        assertEquals("${money(-500)} to ${money(1_000)}", labels[-500L to 1_000L])
        assertEquals("Variable", labels[null])
    }

    @Test
    fun chartBandsReadInTheSameWords() {
        var labels = emptyList<String>()
        composeTestRule.setContent { labels = amountRangeLabels(state, listOf(-3_000L, 1_500L), listOf(-1_500L, 3_000L)) }
        composeTestRule.waitForIdle()

        assertEquals(listOf("${money(-3_000)} to ${money(-1_500)}", "${money(1_500)} to ${money(3_000)}"), labels)
    }
}
