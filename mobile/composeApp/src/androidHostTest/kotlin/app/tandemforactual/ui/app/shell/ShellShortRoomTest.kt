@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.app.sampleState
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.routeContentStateKey
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShellShortRoomTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val session = TandemMobileSession(TandemApiClient(), null, { 0L })
    private lateinit var view: View
    private lateinit var shell: AppShellState

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun selectingAtTheLargestTextLeavesNoRoomForTheHiddenAddButton() {
        val state = sampleState()
        show(state, AppRoute.ACTIVITY, fontScale = 2f)
        assertTrue(listBottom() < windowBottom(), "No strip was held for the add button to begin with")

        composeTestRule.runOnIdle { state.activitySelecting = true }
        composeTestRule.waitForIdle()

        assertEquals(windowBottom(), listBottom())
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land")
    fun theScrolledHeadersTintReachesTheSideOfTheScreen() {
        val state = sampleState()
        val entry = show(state, AppRoute.HOME, fontScale = 1f)
        showSideInset()
        val inset = (SIDE_INSET_DP * view.resources.displayMetrics.density).toInt()
        val resting = pixel(inset + NEAR)

        composeTestRule.runOnIdle { shell.scrolledRoutes[routeContentStateKey(entry, state.selectedBudgetId)] = true }
        composeTestRule.waitForIdle()

        assertNotEquals(resting, pixel(inset + NEAR), "The header took no tint")
        assertEquals(pixel(inset + NEAR), pixel(NEAR))
    }

    private fun show(
        state: AppState,
        route: AppRoute,
        fontScale: Float,
    ): AppRouteEntry {
        val entry = AppRouteEntry(route, 1)
        val backStack = mutableStateListOf(entry)
        composeTestRule.setContent {
            view = LocalView.current
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
                ShellUnderTest(state, session, backStack) { shell = it }
            }
        }
        composeTestRule.waitForIdle()
        return entry
    }

    private fun showSideInset() {
        composeTestRule.runOnUiThread {
            val width = (SIDE_INSET_DP * view.resources.displayMetrics.density).toInt()
            val insets =
                WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(width, 0, 0, 0)).build()
            ViewCompat.dispatchApplyWindowInsets(view, insets)
        }
        composeTestRule.waitForIdle()
    }

    private fun pixel(x: Int) =
        composeTestRule
            .onRoot()
            .captureToImage()
            .toPixelMap()[x, NEAR]

    private fun listBottom() =
        composeTestRule
            .onNode(hasScrollToIndexAction())
            .fetchSemanticsNode()
            .boundsInRoot.bottom

    private fun windowBottom() =
        composeTestRule
            .onRoot()
            .fetchSemanticsNode()
            .boundsInRoot.bottom

    private companion object {
        const val SIDE_INSET_DP = 48
        const val NEAR = 4
    }
}
