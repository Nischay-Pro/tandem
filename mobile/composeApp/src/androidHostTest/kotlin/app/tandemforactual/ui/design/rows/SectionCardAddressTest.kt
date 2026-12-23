package app.tandemforactual.ui.design.rows

import androidx.compose.material.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w320dp-h470dp-xhdpi")
class SectionCardAddressTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val address = "tandem-demo.budgets.nischay.example.pro"

    @Test
    fun aServerAddressTitleIsCutInTheMiddleAtLargeTextAndSaysItAllToScreenReaders() {
        show(titleIsAddress = true)

        composeTestRule.onNode(hasContentDescription(address)).assertExists()
    }

    @Test
    fun anotherTitleKeepsWrapping() {
        show(titleIsAddress = false)

        composeTestRule.onNode(hasContentDescription(address)).assertDoesNotExist()
    }

    private fun show(titleIsAddress: Boolean) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    SectionCard(address, titleIsAddress = titleIsAddress) { Text("Budget") }
                }
            }
        }
    }
}
