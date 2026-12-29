@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.app.sampleState
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.Workspace
import app.tandemforactual.ui.core.state.WorkspaceLayout
import app.tandemforactual.ui.design.feedback.TandemHaptics
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class FullScreenCoverTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val home = AppRouteEntry(AppRoute.HOME, 1)
    private val backStack = mutableStateListOf(home)
    private lateinit var shell: AppShellState
    private var nextEntry = 2L

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun nothingUnderYearInReviewCanBeReachedOnAPhone() = assertCoveredWhileOpen(WorkspaceLayout.SINGLE)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun neitherPaneNorTheRailCanBeReachedOnATabletWorkspace() = assertCoveredWhileOpen(WorkspaceLayout.TWO)

    private fun assertCoveredWhileOpen(layout: WorkspaceLayout) {
        composeTestRule.setContent { Frame(layout) }
        composeTestRule.waitForIdle()
        val beneath = { composeTestRule.onAllNodesWithText("Activity") }
        val count = beneath().fetchSemanticsNodes().size
        assertTrue(count > 0)
        beneath()[0].requestFocus()

        openStory()

        beneath().assertCountEquals(0)
        // Each control of the story in turn, from a story just opened: one that closes it must not hand the
        // next key press to the screen underneath.
        for (tabs in 1..MOST_TABS) {
            composeTestRule.onRoot().performKeyInput {
                repeat(tabs) { pressKey(Key.Tab) }
                pressKey(Key.Enter)
            }
            composeTestRule.waitForIdle()
            assertTrue(
                backStack.all { it.route == AppRoute.HOME || it.route == AppRoute.YEAR_REVIEW },
                "$tabs tabs reached ${backStack.map { it.route }}",
            )
            assertEquals(false, shell.showQuickJump, "$tabs tabs")
            closeStory()
            beneath()[0].requestFocus()
            openStory()
            beneath().assertCountEquals(0)
        }

        closeStory()

        beneath().assertCountEquals(count)
        try {
            beneath()[0].assertIsFocused()
        } catch (failure: AssertionError) {
            throw AssertionError("Focus is on ${focused()}, not on the opener", failure)
        }
    }

    private fun focused(): String =
        composeTestRule
            .onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Focused, true), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .joinToString { node ->
                val name = node.config.getOrNull(SemanticsProperties.ContentDescription) ?: node.config.getOrNull(SemanticsProperties.Text)
                "node ${node.id} $name at ${node.boundsInRoot}"
            }.ifEmpty { "nothing" }

    private fun openStory() {
        composeTestRule.runOnIdle { backStack.add(AppRouteEntry(AppRoute.YEAR_REVIEW, nextEntry++)) }
        composeTestRule.waitForIdle()
    }

    private fun closeStory() {
        composeTestRule.runOnIdle { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) }
        composeTestRule.waitForIdle()
    }

    @Composable
    private fun Frame(layout: WorkspaceLayout) {
        val inputMode = LocalInputModeManager.current
        SideEffect { inputMode.requestInputMode(InputMode.Keyboard) }
        val appShell =
            remember {
                AppShellState(backStack, mutableStateOf(10L), mutableStateOf(""), mutableStateOf(false))
                    .also { shell = it }
            }
        val state =
            remember {
                sampleState().apply { workspace = Workspace(layout, listOf(AppRoute.HOME, AppRoute.BUDGET)) }
            }
        TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
            val ctx =
                ShellContext(
                    testShellEnvironment(),
                    state,
                    appShell,
                    BudgetScopedShellState(),
                    remember { TandemMobileSession(TandemApiClient(), null, { 0L }) },
                    ShellNavigator(appShell, state, rememberCoroutineScope(), true),
                    rememberSaveableStateHolder(),
                    LocalUriHandler.current,
                    TandemHaptics(LocalHapticFeedback.current, enabled = false),
                )
            ShellFrame(ctx, isAppInForeground = true)
        }
    }

    private companion object {
        const val MOST_TABS = 8
    }
}
