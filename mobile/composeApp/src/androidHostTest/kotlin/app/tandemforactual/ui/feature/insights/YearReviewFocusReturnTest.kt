@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.insights

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class YearReviewFocusReturnTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var reading by mutableStateOf(true)
    private lateinit var inputMode: InputModeManager

    @Test
    @OptIn(ExperimentalComposeUiApi::class)
    @Config(qualifiers = "w360dp-h640dp-mdpi")
    fun focusGoesBackToTheButtonThatOpenedAPage() {
        val navigation =
            AppNavigation(
                open = { reading = false },
                reset = {},
                replaceTop = {},
                newTransaction = {},
                selectTab = {},
                back = {},
                backToList = {},
            )
        val snapshot = YearReviewTandemSnapshot(0, 0, 0, 0, null, 2, 0, null, 0, null)
        composeTestRule.setContent {
            inputMode = LocalInputModeManager.current
            val saved = rememberSaveableStateHolder()
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                if (reading) saved.SaveableStateProvider("year") { StoryPage(snapshot, navigation) }
            }
        }
        composeTestRule.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        val edit = composeTestRule.onNodeWithText("Edit")
        edit.performScrollTo().performSemanticsAction(SemanticsActions.RequestFocus)
        edit.assertIsFocused()

        edit.performKeyInput { pressKey(Key.Enter) }
        edit.assertDoesNotExist()
        composeTestRule.runOnIdle { reading = true }
        composeTestRule.waitForIdle()

        edit.assertIsFocused()
    }

    @Composable
    private fun StoryPage(
        snapshot: YearReviewTandemSnapshot,
        navigation: AppNavigation,
    ) {
        val state = AppState()
        val page = YearReviewStagePage(YearReviewPageKind.BALANCES, YearReviewTone.BOLD, yearReviewSeason(0, 1), "Balances")
        YearReviewStage(state, listOf(page), emptyList(), "2026", 0, {}, {}) {
            YearReviewPageLayout("Balances", hero = {}, aside = yearReviewPlanAtoms(state, snapshot, navigation))
        }
    }
}
