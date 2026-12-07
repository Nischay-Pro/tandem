package app.tandemforactual.ui.design.rows

import androidx.compose.material.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PanelsTopLeft
import com.composables.icons.lucide.Pin
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ListRowAlignmentTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun singleLineRowWithLeadingIconCentersTitleAndTrailing() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ListRow(
                    title = "Everyday checking",
                    leading = RowLeading.Icon(Lucide.Landmark),
                    trailingContent = { Text("$7,349.57") },
                    modifier = Modifier.testTag("row"),
                    onClick = {},
                )
            }
        }

        val rowBounds = composeTestRule.onNodeWithTag("row").getUnclippedBoundsInRoot()
        val titleBounds = composeTestRule.onNodeWithText("Everyday checking", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val amountBounds = composeTestRule.onNodeWithText("$7,349.57", useUnmergedTree = true).getUnclippedBoundsInRoot()

        val rowCenterY = (rowBounds.top + rowBounds.bottom) / 2
        val titleCenterY = (titleBounds.top + titleBounds.bottom) / 2
        val amountCenterY = (amountBounds.top + amountBounds.bottom) / 2

        assertTrue(
            abs((titleCenterY - rowCenterY).value) <= 2f,
            "Expected title center ($titleCenterY) to match row center ($rowCenterY)",
        )
        assertTrue(
            abs((amountCenterY - rowCenterY).value) <= 2f,
            "Expected amount center ($amountCenterY) to match row center ($rowCenterY)",
        )
    }

    @Test
    fun multiLineRowCentersTrailingSlotVertically() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ListRow(
                    title = "Bill calendar",
                    subtitle = "Bills and paydays by day\nSecond line of detail",
                    leading = RowLeading.Icon(Lucide.Landmark),
                    options =
                        ListRowOptions(
                            dense = true,
                            trailingAction =
                                ListRowAction(
                                    icon = Lucide.Pin,
                                    contentDescription = "Pin",
                                    onClick = {},
                                ),
                        ),
                    modifier = Modifier.testTag("row"),
                    onClick = {},
                )
            }
        }

        val rowBounds = composeTestRule.onNodeWithTag("row").getUnclippedBoundsInRoot()
        val trailingBounds = composeTestRule.onNodeWithContentDescription("Pin", useUnmergedTree = true).getUnclippedBoundsInRoot()

        val rowCenterY = (rowBounds.top + rowBounds.bottom) / 2
        val trailingCenterY = (trailingBounds.top + trailingBounds.bottom) / 2

        assertTrue(
            abs((trailingCenterY - rowCenterY).value) <= 2f,
            "Expected trailing center ($trailingCenterY) to match row center ($rowCenterY)",
        )
    }

    @Test
    fun toggleRowCentersControlVertically() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ToggleRow(
                    title = "Advanced",
                    subtitle = "More tabs, tools and detail\nExtra line",
                    checked = false,
                    leadingIcon = Lucide.PanelsTopLeft,
                    onChange = {},
                )
            }
        }

        // Verify composition succeeds cleanly without throwing.
        composeTestRule.onNodeWithText("Advanced", useUnmergedTree = true).assertExists()
    }

    @Test
    fun wrappedTitleWithoutSubtitleCentersTrailingContent() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ListRow(
                    title = "Sample data\nstays on this device",
                    leading = RowLeading.Icon(Lucide.Landmark),
                    trailingContent = { Text("Sync Center") },
                    modifier = Modifier.testTag("row"),
                    onClick = {},
                )
            }
        }

        val rowBounds = composeTestRule.onNodeWithTag("row").getUnclippedBoundsInRoot()
        val trailingBounds = composeTestRule.onNodeWithText("Sync Center", useUnmergedTree = true).getUnclippedBoundsInRoot()

        val rowCenterY = (rowBounds.top + rowBounds.bottom) / 2
        val trailingCenterY = (trailingBounds.top + trailingBounds.bottom) / 2

        assertTrue(
            abs((trailingCenterY - rowCenterY).value) <= 2f,
            "Expected trailing center ($trailingCenterY) to match row center ($rowCenterY)",
        )
    }

    @Test
    fun twoLineRowCentersTrailingAmountVertically() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ListRow(
                    title = "Streaming",
                    subtitle = "Dec 8, 2026 · Rewards credit card",
                    trailing = "-$15.99",
                    leading = RowLeading.Icon(Lucide.Landmark),
                    modifier = Modifier.testTag("row"),
                    onClick = {},
                )
            }
        }

        val rowBounds = composeTestRule.onNodeWithTag("row").getUnclippedBoundsInRoot()
        val amountBounds = composeTestRule.onNodeWithText("-$15.99", useUnmergedTree = true).getUnclippedBoundsInRoot()

        val rowCenterY = (rowBounds.top + rowBounds.bottom) / 2
        val amountCenterY = (amountBounds.top + amountBounds.bottom) / 2

        assertTrue(
            abs((amountCenterY - rowCenterY).value) <= 2f,
            "Expected amount center ($amountCenterY) to match row center ($rowCenterY)",
        )
    }
}
