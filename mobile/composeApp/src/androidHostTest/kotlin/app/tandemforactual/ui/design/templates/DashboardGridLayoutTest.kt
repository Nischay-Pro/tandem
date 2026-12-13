@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.HEADER_TAG
import app.tandemforactual.ui.PAGE_TAG
import app.tandemforactual.ui.app.FloatingActionClearance
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemLayout
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.currentWindowSizeInfo
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class DashboardGridLayoutTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun phonesStackCardsInOneColumn() {
        renderGrid()
        assertEquals(1, columnCount())
        assertReadingOrderTopToBottom()
    }

    @Test
    @Config(qualifiers = "w840dp-h1200dp")
    fun expandedWindowsShowTwoColumns() {
        renderGrid()
        assertEquals(2, columnCount())
        assertFullWidthCardSpansTheGrid()
    }

    @Test
    @Config(qualifiers = "w1200dp-h900dp")
    fun largeWindowsShowThreeColumns() {
        renderGrid()
        assertEquals(3, columnCount())
        assertFullWidthCardSpansTheGrid()
    }

    @Test
    @Config(qualifiers = "w1600dp-h1000dp")
    fun extraLargeWindowsCapTheDashboardWidth() {
        renderGrid()
        assertEquals(3, columnCount())
        val header = bounds(HEADER_TAG)
        assertEquals(TandemLayout.dashboardContentWidth.value, (header.right - header.left).value, 1f)
    }

    @Test
    @Config(qualifiers = "w840dp-h1200dp")
    fun aCardWithNoPartnerSpansTheWholeRow() {
        render {
            PageGrid(
                listOf(
                    DashboardCard(HEADER_TAG, fullWidth = true) { TestCard(HEADER_TAG, 40) },
                    DashboardCard("card-0") { TestCard("card-0", 120) },
                ),
            )
        }
        val header = bounds(HEADER_TAG)
        val card = bounds("card-0")
        assertEquals(header.left, card.left)
        assertEquals(header.right.value, card.right.value, 1f)
    }

    @Test
    @Config(qualifiers = "w1200dp-h900dp")
    fun twoCardsInThreeColumnsShareTheWidth() {
        render {
            PageGrid(
                listOf(DashboardCard(HEADER_TAG, fullWidth = true) { TestCard(HEADER_TAG, 40) }) +
                    (0..1).map { index -> DashboardCard("card-$index") { TestCard("card-$index", 100) } },
            )
        }
        val header = bounds(HEADER_TAG)
        assertEquals(header.left, bounds("card-0").left)
        assertEquals(header.right.value, bounds("card-1").right.value, 1f)
        assertEquals(bounds("card-0").top, bounds("card-1").top)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun phonesPutSupportingContentBelowTheMainContent() {
        renderColumns()
        val primary = bounds(PRIMARY_TAG)
        val secondary = bounds(SECONDARY_TAG)
        assertEquals(primary.left, secondary.left)
        assertTrue(secondary.top >= primary.bottom)
    }

    @Test
    @Config(qualifiers = "w840dp-h1200dp")
    fun expandedWindowsPutSupportingContentBesideTheMainContent() {
        renderColumns()
        val primary = bounds(PRIMARY_TAG)
        val secondary = bounds(SECONDARY_TAG)
        assertEquals(primary.top, secondary.top)
        assertTrue(secondary.left >= primary.right)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun pageGridLeavesRoomForFloatingActionClearance() {
        val clearance = FloatingActionClearance
        render(clearance) {
            PageGrid(
                (0 until CLEARANCE_CARD_COUNT).map { index ->
                    DashboardCard("card-$index") { TestCard("card-$index", 80) }
                },
            )
        }
        repeat(12) { composeTestRule.onNodeWithTag(PAGE_TAG).performTouchInput { swipeUp() } }
        composeTestRule.waitForIdle()
        val page = composeTestRule.onNodeWithTag(PAGE_TAG).getBoundsInRoot()
        val lastCard = composeTestRule.onNodeWithTag("card-${CLEARANCE_CARD_COUNT - 1}").getBoundsInRoot()
        assertTrue(lastCard.bottom <= page.bottom - clearance)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun pageColumnsLeavesRoomForFloatingActionClearance() {
        val clearance = FloatingActionClearance
        render(clearance) {
            PageColumns(
                primary = { repeat(8) { index -> TestCard("primary-$index", 100) } },
                secondary = { repeat(8) { index -> TestCard("secondary-$index", 100) } },
            )
        }
        repeat(12) { composeTestRule.onNodeWithTag(PAGE_TAG).performTouchInput { swipeUp() } }
        composeTestRule.waitForIdle()
        val page = composeTestRule.onNodeWithTag(PAGE_TAG).getBoundsInRoot()
        val lastCard = composeTestRule.onNodeWithTag("secondary-7").getBoundsInRoot()
        assertTrue(lastCard.bottom <= page.bottom - clearance)
    }

    @Test
    @Config(qualifiers = "w840dp-h1200dp")
    fun twoColumnPageColumnsLeavesRoomForFloatingActionClearance() {
        val clearance = FloatingActionClearance
        render(clearance) {
            PageColumns(
                primary = { repeat(15) { index -> TestCard("primary-$index", 100) } },
                secondary = { TestCard(SECONDARY_TAG, 120) },
            )
        }
        repeat(12) { composeTestRule.onNodeWithTag(PAGE_TAG).performTouchInput { swipeUp() } }
        composeTestRule.waitForIdle()
        val page = composeTestRule.onNodeWithTag(PAGE_TAG).getBoundsInRoot()
        val lastCard = composeTestRule.onNodeWithTag("primary-14").getBoundsInRoot()
        assertTrue(lastCard.bottom <= page.bottom - clearance)
    }

    @Test
    @Config(qualifiers = "w840dp-h1200dp")
    fun dashboardGridMovesCardsAcrossColumnsAndResizesWithMotionEnabled() {
        var columns by mutableStateOf(1)
        var width by mutableStateOf(600.dp)
        var cards by mutableStateOf(
            CARD_HEIGHTS.mapIndexed { index, height -> DashboardCard("card-$index") { TestCard("card-$index", height) } },
        )
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = false) {
                Box(Modifier.width(width)) {
                    DashboardGrid(columns = columns, cards = cards, gap = 16.dp)
                }
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(0f, bounds("card-1").left.value, 1f)

        columns = 2
        composeTestRule.waitForIdle()
        assertEquals(0f, bounds("card-1").top.value, 1f)
        assertTrue(bounds("card-1").left >= bounds("card-0").right)

        val beforeResizeLeft = bounds("card-1").left
        width = 620.dp
        composeTestRule.waitForIdle()
        assertTrue(bounds("card-1").left > beforeResizeLeft)

        cards = cards.drop(1)
        composeTestRule.waitForIdle()
        assertEquals(0f, bounds("card-1").left.value, 1f)
        assertEquals(0f, bounds("card-1").top.value, 1f)
    }

    private fun renderGrid() {
        render {
            PageGrid(
                listOf(DashboardCard(HEADER_TAG, fullWidth = true) { TestCard(HEADER_TAG, 40) }) +
                    CARD_HEIGHTS.mapIndexed { index, height -> DashboardCard("card-$index") { TestCard("card-$index", height) } },
            )
        }
    }

    private fun renderColumns() {
        render {
            PageColumns(
                primary = { TestCard(PRIMARY_TAG, 200) },
                secondary = { TestCard(SECONDARY_TAG, 120) },
            )
        }
    }

    private fun render(
        clearance: Dp = 0.dp,
        content: @Composable () -> Unit,
    ) {
        composeTestRule.setContent {
            val window = currentWindowSizeInfo()
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalFloatingActionClearance provides clearance) {
                    Row(Modifier.fillMaxSize()) {
                        if (window.usesRail) Spacer(Modifier.width(TandemLayout.railWidth))
                        Box(Modifier.weight(1f).fillMaxSize().testTag(PAGE_TAG)) { content() }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun bounds(tag: String): DpRect = composeTestRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()

    private fun columnCount(): Int =
        CARD_HEIGHTS.indices
            .map { bounds("card-$it").left }
            .distinct()
            .size

    private fun assertReadingOrderTopToBottom() {
        val tops = CARD_HEIGHTS.indices.map { bounds("card-$it").top }
        assertEquals(tops.sortedBy { it.value }, tops)
    }

    private fun assertFullWidthCardSpansTheGrid() {
        val header = bounds(HEADER_TAG)
        val cards = CARD_HEIGHTS.indices.map { bounds("card-$it") }
        assertEquals(header.left, cards.minOf { it.left.value }.dp)
        assertEquals(header.right.value, cards.maxOf { it.right.value }, 4f)
        assertTrue(cards.all { it.top >= header.bottom })
    }

    private companion object {
        const val PRIMARY_TAG = "primary"
        const val SECONDARY_TAG = "secondary"
        const val CLEARANCE_CARD_COUNT = 16
        val CARD_HEIGHTS = listOf(120, 80, 100, 60, 90, 110)
    }
}

@Composable
private fun TestCard(
    tag: String,
    height: Int,
) {
    Box(Modifier.fillMaxWidth().height(height.dp).testTag(tag)) { Text(tag) }
}
