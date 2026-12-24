package app.tandemforactual.ui.design.rows

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MetaLineTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun showLarge(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                    Box(Modifier.width(240.dp)) { content() }
                }
            }
        }
    }

    @Test
    fun aWrappedLineNeverStartsWithTheDot() {
        showLarge {
            MetaLine(
                listOf<@Composable () -> Unit>(
                    { Text("Budgeted") },
                    { Text("4 categories") },
                ),
            )
        }
        val first = composeTestRule.onNodeWithText("Budgeted").getUnclippedBoundsInRoot()
        val dot = composeTestRule.onNodeWithTag(META_SEPARATOR_TAG).getUnclippedBoundsInRoot()
        val second = composeTestRule.onNodeWithText("4 categories").getUnclippedBoundsInRoot()
        assertTrue(dot.left > first.right)
        assertTrue(dot.top < first.bottom)
        assertTrue(second.top >= first.bottom || second.left > dot.right)
    }

    @Test
    fun aWordAndItsAmountStayASpaceApartAtLargeText() {
        showLarge { LabeledAmount("Assigned", "$180.00", privacyModeEnabled = false, fractionDigits = 2) }
        val label = composeTestRule.onNodeWithText("Assigned").getUnclippedBoundsInRoot()
        val amount = composeTestRule.onNodeWithText("$180.00").getUnclippedBoundsInRoot()
        assertTrue(amount.left - label.right >= 6.dp)
    }

    @Test
    fun theAmountCanComeFirst() {
        showLarge { LabeledAmount("assigned", "$1,080.00", privacyModeEnabled = false, fractionDigits = 2, amountFirst = true) }
        val amount = composeTestRule.onNodeWithText("$1,080.00").getUnclippedBoundsInRoot()
        val label = composeTestRule.onNodeWithText("assigned").getUnclippedBoundsInRoot()
        assertTrue(label.left - amount.right >= 6.dp)
    }
}
