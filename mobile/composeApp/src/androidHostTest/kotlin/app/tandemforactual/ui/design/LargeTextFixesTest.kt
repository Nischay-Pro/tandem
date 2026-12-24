@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import app.tandemforactual.ui.core.SHEET_CARD_BODY_TAG
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.rows.SideBySideOrStacked
import app.tandemforactual.ui.design.sheets.SheetCard
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LargeTextFixesTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(
        fontScale: Float,
        width: Dp = 360.dp,
        content: @Composable () -> Unit,
    ) {
        composeTestRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = fontScale)) {
                TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                    Box(Modifier.width(width)) { content() }
                }
            }
        }
    }

    @Composable
    private fun SheetWithAction() {
        Box(Modifier.height(400.dp)) {
            SheetCard(
                actions = { TandemActionButton("Restore", TandemActionButtonTone.PRIMARY, Modifier.fillMaxWidth(), onClick = {}) },
            ) {
                repeat(12) { Text("Option $it") }
            }
        }
    }

    private val restoreInBody = hasText("Restore") and hasAnyAncestor(hasTestTag(SHEET_CARD_BODY_TAG))

    @Test
    fun aShortSheetAtLargeTextScrollsItsButtonsWithTheBody() {
        show(2f) { SheetWithAction() }
        composeTestRule.onNode(restoreInBody).assertExists()
    }

    @Test
    fun aSheetAtNormalTextKeepsItsButtonsPinnedBelowTheBody() {
        show(1f) { SheetWithAction() }
        composeTestRule.onNodeWithText("Restore").assertExists()
        composeTestRule.onNode(restoreInBody).assertDoesNotExist()
    }

    @Test
    fun figuresShareARowAtNormalTextAndStackAtLargeText() {
        val figures =
            listOf<@Composable (Modifier) -> Unit>(
                { box -> Box(box) { Text("Income 3,200.00") } },
                { box -> Box(box) { Text("Spending 1,515.00") } },
            )
        show(1f) { SideBySideOrStacked(figures) }
        val first = composeTestRule.onNodeWithText("Income 3,200.00").getUnclippedBoundsInRoot()
        val second = composeTestRule.onNodeWithText("Spending 1,515.00").getUnclippedBoundsInRoot()
        assertTrue(second.left >= first.right)
    }

    @Test
    fun figuresStackAtLargeText() {
        val figures =
            listOf<@Composable (Modifier) -> Unit>(
                { box -> Box(box) { Text("Income 3,200.00") } },
                { box -> Box(box) { Text("Spending 1,515.00") } },
            )
        show(2f) { SideBySideOrStacked(figures) }
        val first = composeTestRule.onNodeWithText("Income 3,200.00").getUnclippedBoundsInRoot()
        val second = composeTestRule.onNodeWithText("Spending 1,515.00").getUnclippedBoundsInRoot()
        assertTrue(second.top >= first.bottom)
    }

    @Test
    fun aValueMovesUnderItsDescriptionWhenTheDescriptionWouldBeSqueezedAtLargeText() {
        show(2f, width = 250.dp) {
            ListRow(
                title = "Version",
                subtitle = "The release this device runs",
                trailing = "2026.12.1",
                leading = RowLeading.None,
            )
        }
        val subtitle = composeTestRule.onNodeWithText("The release this device runs").getUnclippedBoundsInRoot()
        val value = composeTestRule.onNodeWithText("2026.12.1").getUnclippedBoundsInRoot()
        assertTrue(value.top >= subtitle.bottom, "subtitle $subtitle value $value")
    }
}
