package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PageColumnLayoutTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aWeightedPageColumnLeavesItsFixedHeightSiblingItsHeight() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column(Modifier.height(400.dp)) {
                    PageColumn(modifier = Modifier.weight(1f).testTag("page")) { Text("Form") }
                    Box(Modifier.fillMaxWidth().height(200.dp).testTag("keypad"))
                }
            }
        }
        val page = composeTestRule.onNodeWithTag("page").getUnclippedBoundsInRoot()
        val keypad = composeTestRule.onNodeWithTag("keypad").getUnclippedBoundsInRoot()
        assertEquals(200.dp, keypad.bottom - keypad.top)
        assertEquals(200.dp, page.bottom - page.top)
    }
}
