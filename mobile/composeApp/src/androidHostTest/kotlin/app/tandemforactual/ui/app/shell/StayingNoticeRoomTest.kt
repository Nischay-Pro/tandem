@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.app.sampleState
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.design.feedback.InlineMessageKind
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val MESSAGE = "Restored “Household 2026 (restored)” as a new budget."

@RunWith(RobolectricTestRunner::class)
class StayingNoticeRoomTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val session = TandemMobileSession(TandemApiClient(), null, { 0L })
    private val fontScale = mutableStateOf(1f)
    private lateinit var view: View

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun openingABudgetKeepsItsButtonClear() = assertNothingCovered(AppRoute.FIRST_SYNC)

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun aListKeepsItsRowsClearAtTheLargestText() {
        fontScale.value = LARGEST_TEXT
        assertNothingCovered(AppRoute.ACTIVITY)
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land")
    fun aShortWindowKeepsThePageClear() = assertNothingCovered(AppRoute.FIRST_SYNC)

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun aTabletKeepsThePageClear() = assertNothingCovered(AppRoute.HOME)

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun theNoticeKeepsThePageClearWhileTheKeyboardIsUp() {
        show(AppRoute.FIRST_SYNC)
        showKeyboard()

        assertClearOfNotice(AppRoute.FIRST_SYNC)
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land")
    fun theNoticeWaitsWhileTheKeyboardLeavesAShortWindowNoRoom() {
        show(AppRoute.FIRST_SYNC)
        composeTestRule.onNodeWithText(MESSAGE).assertExists()

        showKeyboard()

        composeTestRule.onNodeWithText(MESSAGE).assertDoesNotExist()
        assertEquals(1, session.transactions.undoNotices.size)
    }

    private fun assertNothingCovered(route: AppRoute) {
        show(route)
        assertClearOfNotice(route)
        composeTestRule
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .fetchSemanticsNodes()
            .indices
            .forEach { index ->
                composeTestRule
                    .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))[index]
                    .fetchSemanticsNode()
                    .config
                    .getOrNull(SemanticsActions.ScrollBy)
                    ?.action
                    ?.let { scroll -> composeTestRule.runOnIdle { scroll(0f, FAR) } }
            }
        composeTestRule.waitForIdle()
        assertClearOfNotice(route)
    }

    private fun show(route: AppRoute) {
        val state = sampleState().apply { hasCompletedSyncOnboarding = true }
        val backStack = mutableStateListOf(AppRouteEntry(route, 1))
        composeTestRule.setContent {
            view = LocalView.current
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale.value)) {
                ShellUnderTest(state, session, backStack)
            }
        }
        composeTestRule.runOnIdle {
            session.transactions.showNotice(MESSAGE.asUiText(), state.selectedBudgetId, InlineMessageKind.SUCCESS) {}
        }
        composeTestRule.waitForIdle()
    }

    private fun showKeyboard() {
        composeTestRule.runOnUiThread {
            val height = (KEYBOARD_DP * view.resources.displayMetrics.density).toInt()
            val insets = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, height)).build()
            ViewCompat.dispatchApplyWindowInsets(view, insets)
        }
        composeTestRule.waitForIdle()
    }

    /** No words and no control of the page share any of the notice's room. */
    private fun assertClearOfNotice(route: AppRoute) {
        val message = composeTestRule.onNodeWithText(MESSAGE).fetchSemanticsNode()
        val close = composeTestRule.onNodeWithContentDescription("Dismiss message").fetchSemanticsNode()
        val notice =
            Rect(
                minOf(message.boundsInRoot.left, close.boundsInRoot.left),
                minOf(message.boundsInRoot.top, close.boundsInRoot.top),
                maxOf(message.boundsInRoot.right, close.boundsInRoot.right),
                maxOf(message.boundsInRoot.bottom, close.boundsInRoot.bottom),
            )
        val page =
            composeTestRule
                .onAllNodes(
                    SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) or
                        SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick),
                ).fetchSemanticsNodes()
                .filter { it.id != message.id && it.id != close.id }
        assertTrue(page.isNotEmpty(), "$route shows nothing")
        val covered = page.filter { it.boundsInRoot.overlaps(notice) }.map { "${it.config} ${it.boundsInRoot}" }
        assertEquals(emptyList(), covered, "Under the notice at $notice on $route")
        assertEquals(0, composeTestRule.onAllNodesWithText(MESSAGE).fetchSemanticsNodes().size - 1)
    }

    private companion object {
        const val LARGEST_TEXT = 2f
        const val KEYBOARD_DP = 280
        const val FAR = 100_000f
    }
}
