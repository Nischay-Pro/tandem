@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import app.tandemforactual.ui.core.AMOUNT_KEYPAD_TAG
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The rendered keypad: one height for every kind of number, digits in the same place, every key a full touch target. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w411dp-h923dp")
class AmountKeypadGridTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val variants =
        listOf(
            AmountKeypadActions({}, {}, {}, {}, {}, onDecimal = {}),
            AmountKeypadActions({}, {}, {}, {}, {}, onDecimal = {}, calculates = false),
            AmountKeypadActions({}, {}, {}, {}, {}, onDecimal = {}, calculates = false, onSign = {}),
            AmountKeypadActions({}, {}, {}, {}, {}),
        )

    private var current by mutableStateOf(variants.first())
    private var width by mutableStateOf(280)

    private fun show(fontScale: Float) {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                    AmountKeypad(current, Modifier.width(width.dp))
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun keypad() = composeTestRule.onNodeWithTag(AMOUNT_KEYPAD_TAG).getUnclippedBoundsInRoot()

    private fun key(description: String) =
        composeTestRule
            .onNode(hasContentDescription(description) and hasClickAction() and hasAnyAncestor(hasTestTag(AMOUNT_KEYPAD_TAG)))
            .getUnclippedBoundsInRoot()

    private fun allKeys(): List<DpRect> {
        val nodes = composeTestRule.onAllNodes(hasClickAction() and hasAnyAncestor(hasTestTag(AMOUNT_KEYPAD_TAG)))
        return (0 until nodes.fetchSemanticsNodes().size).map { nodes[it].getUnclippedBoundsInRoot() }
    }

    private fun <T> eachVariant(read: () -> T): List<T> =
        variants.map {
            current = it
            composeTestRule.waitForIdle()
            read()
        }

    @Test
    fun theHeightAndTheDigitsAreTheSameForEveryKindOfNumber() {
        show(1f)
        listOf(240, 280, 411).forEach { wide ->
            width = wide
            assertEquals(1, eachVariant { keypad() }.toSet().size, "one keypad size at width $wide")
            assertEquals(1, eachVariant { key("5") }.toSet().size, "the 5 stays put at width $wide")
            assertEquals(1, eachVariant { key("0").left }.toSet().size, "the 0 stays put at width $wide")
        }
    }

    @Test
    @Config(qualifiers = "en-rUS-w280dp-h800dp")
    fun everyKeyIsAFullTouchTargetAtDoubleTextSize() {
        show(2f)
        eachVariant { allKeys() }.forEach { keys ->
            assertTrue(keys.size >= 12)
            keys.forEach { assertTrue(it.height >= 48.dp, "a key is ${it.height} high") }
        }
    }
}
