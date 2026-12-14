package app.tandemforactual.wear.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.AppScaffold
import app.tandemforactual.watch.WatchBill
import app.tandemforactual.watch.WatchState
import app.tandemforactual.watch.WatchSummary
import app.tandemforactual.wear.data.LinkStatus
import app.tandemforactual.wear.data.WatchText
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class RoundScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val bill = WatchBill("Internet", "2026-11-24", -6_000)

    private val summary =
        WatchSummary(
            version = WatchSummary.VERSION,
            state = WatchState.VISIBLE,
            budgetName = "Demo household",
            sentAtEpochMs = 1_795_255_200_000L,
            syncedAtEpochMs = 1_795_255_200_000L,
            leftToSpendMinor = 84_265,
            perDayMinor = 9_362,
            daysLeft = 9,
            nextBillOnGlance = true,
            quickAdd = false,
            bills = listOf(bill, WatchBill("Phone", "2026-11-28", -4_500)),
        )

    private fun showGlance(): Rect {
        composeTestRule.setContent {
            Box(Modifier.requiredSize(SCREEN_DP.dp).testTag("screen")) {
                TandemWearTheme {
                    AppScaffold {
                        GlancePager(summary, 0, 0, null, GlanceLink(LinkStatus.LINKED), {}, {}, {}, {}, {})
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        return composeTestRule.onNodeWithTag("screen").fetchSemanticsNode().boundsInRoot
    }

    private fun shownBounds(
        text: String,
        screen: Rect,
    ): List<Rect> =
        composeTestRule
            .onAllNodesWithText(text, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .map { it.boundsInRoot }
            .filter { it.overlaps(screen) }

    private fun nextBillRow(screen: Rect): List<Rect> {
        val rows =
            shownBounds("Next: ${bill.name}", screen) +
                shownBounds(WatchText.billAmount(summary, bill.amountMinor), screen) +
                shownBounds(WatchText.billDate(bill.date), screen) +
                shownBounds(WatchText.billDate(bill.date, weekday = false), screen)
        assertTrue("the next bill row is on screen", rows.isNotEmpty())
        return rows
    }

    @Test
    @Config(qualifiers = "w227dp-h227dp-round-xhdpi")
    fun theNextBillRowStaysInsideARoundScreen() {
        val screen = showGlance()
        val radius = screen.width / 2f
        nextBillRow(screen).forEach { row ->
            listOf(row.topLeft, row.topRight, row.bottomLeft, row.bottomRight).forEach { corner ->
                val distance = hypot(corner.x - screen.center.x, corner.y - screen.center.y)
                assertTrue("$corner of $row lies outside the circle", distance <= radius + 1f)
            }
        }
    }

    private fun assertShownInFull(text: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        composeTestRule
            .onNodeWithText(text, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertEquals(1, layout.lineCount)
        assertFalse("$text is cut short", layout.isLineEllipsized(0))
        assertFalse("$text overflows", layout.hasVisualOverflow)
    }

    @Test
    @Config(qualifiers = "w227dp-h227dp-round-xhdpi")
    fun theNextBillPayeeIsShownInFullOnARoundScreen() {
        showGlance()
        assertShownInFull("Next: ${bill.name}")
    }

    @Test
    @Config(qualifiers = "w227dp-h227dp-round-xhdpi")
    fun theNextBillAmountIsShownInFullOnARoundScreen() {
        showGlance()
        assertShownInFull(WatchText.billAmount(summary, bill.amountMinor))
        assertShownInFull(WatchText.billDate(bill.date, weekday = false))
    }

    @Test
    @Config(qualifiers = "w227dp-h227dp-round-xhdpi")
    fun theNextBillIsReadAsOneItem() {
        showGlance()
        composeTestRule
            .onNodeWithText("Next: ${bill.name}")
            .assertTextContains(WatchText.billAmount(summary, bill.amountMinor))
            .assertTextContains(WatchText.billDate(bill.date, weekday = false))
    }

    @Test
    @Config(qualifiers = "w227dp-h227dp-notround-xhdpi")
    fun theNextBillRowStaysOnASquareScreen() {
        val screen = showGlance()
        nextBillRow(screen).forEach { row ->
            assertTrue("$row runs off the side", row.left >= screen.left && row.right <= screen.right)
        }
    }

    private companion object {
        const val SCREEN_DP = 227
    }
}
