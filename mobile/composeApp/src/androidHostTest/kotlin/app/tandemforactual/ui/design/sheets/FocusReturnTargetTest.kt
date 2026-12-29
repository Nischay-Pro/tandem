package app.tandemforactual.ui.design.sheets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FocusReturnTargetTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var covered by mutableStateOf(false)

    @Test
    fun theControlThatHadFocusGetsItBackWhenThePageCloses() {
        show()
        composeTestRule.onNodeWithTag(RETURNS).requestFocus()

        coverAndUncover()

        composeTestRule.onNodeWithTag(RETURNS).assertIsFocused()
    }

    @Test
    fun aControlThatFocusHadLeftBeforeDoesNotTakeItBack() {
        show()
        composeTestRule.onNodeWithTag(RETURNS).requestFocus()
        composeTestRule.onNodeWithTag(PLAIN).requestFocus()

        coverAndUncover()

        composeTestRule.onNodeWithTag(RETURNS).assertIsNotFocused()
    }

    private fun show() {
        composeTestRule.setContent {
            val inputMode = LocalInputModeManager.current
            SideEffect { inputMode.requestInputMode(InputMode.Keyboard) }
            val target = rememberFocusReturnTarget(covered)
            Column {
                CompositionLocalProvider(LocalFocusReturnTarget provides target) {
                    Box(Modifier.size(SIDE).testTag(PLAIN).clickable {})
                    Box(
                        Modifier
                            .size(SIDE)
                            .testTag(RETURNS)
                            .focusReturnPoint()
                            .clickable {},
                    )
                }
                Box(Modifier.size(SIDE).testTag(OVER).clickable {})
            }
        }
    }

    private fun coverAndUncover() {
        composeTestRule.runOnIdle { covered = true }
        composeTestRule.onNodeWithTag(OVER).requestFocus()
        composeTestRule.runOnIdle { covered = false }
        composeTestRule.waitForIdle()
    }

    private companion object {
        const val PLAIN = "plain"
        const val RETURNS = "returns"
        const val OVER = "over"
        val SIDE = 48.dp
    }
}
