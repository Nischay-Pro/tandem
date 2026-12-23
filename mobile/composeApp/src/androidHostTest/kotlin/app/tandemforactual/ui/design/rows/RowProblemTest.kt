package app.tandemforactual.ui.design.rows

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.templates.TransactionPickerRow
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Tags
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RowProblemTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var fontScale by mutableFloatStateOf(1f)
    private var direction by mutableStateOf(LayoutDirection.Ltr)
    private var problem by mutableStateOf(RowProblem(MESSAGE))
    private val opened = mutableListOf<String>()

    private fun show() =
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(
                    LocalDensity provides Density(LocalDensity.current.density, fontScale),
                    LocalLayoutDirection provides direction,
                ) {
                    Box(Modifier.width(371.dp)) {
                        Column {
                            TransactionPickerRow("", "Choose category", Lucide.Tags, problem = problem) { opened += "form" }
                            ListRow(
                                "Move transactions to",
                                leading = RowLeading.Icon(Lucide.Tags),
                                options =
                                    ListRowOptions(
                                        problem =
                                            RowProblem("You must select a category.").takeIf {
                                                problem.message !=
                                                    null
                                            },
                                    ),
                                onClick = { opened += "list" },
                            )
                        }
                    }
                }
            }
        }

    private fun bounds(text: String) = composeTestRule.onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()

    private fun assertLinesUp(
        label: String,
        message: String,
    ) {
        val rightToLeft = direction == LayoutDirection.Rtl
        val apart = if (rightToLeft) bounds(label).right - bounds(message).right else bounds(label).left - bounds(message).left
        assertTrue(abs(apart.value) < 1f, "$message starts $apart from $label")
        assertTrue(bounds(message).top >= bounds(label).bottom)
    }

    @Test
    fun theMessageStartsWhereTheLabelStarts() {
        show()
        listOf(1f, 2f).forEach { scale ->
            listOf(LayoutDirection.Ltr, LayoutDirection.Rtl).forEach { layout ->
                fontScale = scale
                direction = layout
                composeTestRule.waitForIdle()
                assertLinesUp("Choose category", MESSAGE)
                assertLinesUp("Move transactions to", "You must select a category.")
            }
        }
    }

    @Test
    fun theRowAndItsMessageAreOneButtonThatReadsBoth() {
        show()

        composeTestRule
            .onNodeWithContentDescription(MESSAGE, substring = true)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
        composeTestRule.onNodeWithText(MESSAGE).performClick()
        composeTestRule.onNodeWithText("You must select a category.").performClick()
        assertEquals(listOf("form", "list"), opened)

        problem = RowProblem(null)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(MESSAGE).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription(MESSAGE, substring = true).assertDoesNotExist()
    }

    private companion object {
        const val MESSAGE = "Choose a category to save this transaction."
    }
}
