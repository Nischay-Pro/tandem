package app.tandemforactual.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.actual.HealthIssue
import app.tandemforactual.data.actual.HealthIssueKind
import app.tandemforactual.data.actual.HealthRow
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.SyncStatusRing
import app.tandemforactual.ui.design.templates.AttentionBanner
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.rememberBreathingEmphasis
import app.tandemforactual.ui.design.theme.rememberBreathingFor
import app.tandemforactual.ui.feature.checkup.DataHealthAllClearCard
import app.tandemforactual.ui.feature.checkup.DataHealthCheckingState
import app.tandemforactual.ui.feature.checkup.HealthIssueCard
import app.tandemforactual.ui.feature.onboarding.StartupScreen
import app.tandemforactual.ui.feature.review.TransactionReviewScreen
import app.tandemforactual.ui.feature.rules.PayeeCleanupStatusBadge
import com.composables.icons.lucide.Cloud
import com.composables.icons.lucide.Lucide
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BreathingAnimationsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    @Test
    fun rememberBreathingEmphasisStaysAtRestWhenInactiveWithMotionEnabled() {
        var emphasis = -1f
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = false) {
                emphasis = rememberBreathingEmphasis(active = false)
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(1f, emphasis)
    }

    @Test
    fun rememberBreathingEmphasisRespectsReduceMotion() {
        var emphasis = -1f
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                emphasis = rememberBreathingEmphasis(active = true)
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(1f, emphasis)
    }

    @Test
    fun rememberBreathingEmphasisAnimatesWhenActiveAndMotionEnabled() {
        var emphasis = -1f
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = false) {
                emphasis = rememberBreathingEmphasis(active = true, durationMillis = 1_600)
            }
        }
        composeTestRule.mainClock.advanceTimeByFrame()
        val initial = emphasis
        composeTestRule.mainClock.advanceTimeBy(800L)
        assertTrue(emphasis < initial && emphasis >= 0f, "expected breathing emphasis to dip mid-cycle, got $emphasis (initial=$initial)")
    }

    @Test
    fun rememberBreathingEmphasisSettlesToRestWhenDeactivated() {
        var active by mutableStateOf(true)
        var emphasis = -1f
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = false) {
                emphasis = rememberBreathingEmphasis(active = active, durationMillis = 1_600)
            }
        }
        composeTestRule.mainClock.advanceTimeBy(800L)
        assertTrue(emphasis < 0.9f, "expected breathing emphasis to move while active, got $emphasis")
        active = false
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()
        assertEquals(1f, emphasis)
    }

    @Test
    fun restingBreathingStopsAfterItsBreaths() {
        var breathing = false
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            breathing = rememberBreathingFor(active = true, breaths = 2, durationMillis = 1_000)
        }
        composeTestRule.mainClock.advanceTimeBy(3_500L)
        assertTrue(breathing)
        composeTestRule.mainClock.advanceTimeBy(1_000L)
        assertFalse(breathing)
    }

    @Test
    fun unboundedBreathingLastsWhileActive() {
        var active by mutableStateOf(true)
        var breathing = false
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            breathing = rememberBreathingFor(active = active, breaths = null, durationMillis = 1_000)
        }
        composeTestRule.mainClock.advanceTimeBy(30_000L)
        assertTrue(breathing)
        active = false
        composeTestRule.mainClock.autoAdvance = true
        composeTestRule.waitForIdle()
        assertFalse(breathing)
    }

    @Test
    fun syncStatusRingSettlesIdleWithoutReduceMotion() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = false) {
                SyncStatusRing(Lucide.Cloud, Color.White, active = false, caption = "Synced")
            }
        }
        composeTestRule.onNodeWithText("Synced").assertExists()
    }

    @Test
    fun dataHealthStatesAndIssueExpansionRender() {
        val issue = HealthIssue(HealthIssueKind.UNCATEGORIZED, listOf(HealthRow("t1", "Corner Shop", "2026-11-19", -1250L, "Checking")))
        var open by mutableStateOf(false)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    DataHealthCheckingState()
                    DataHealthAllClearCard()
                    HealthIssueCard(
                        issue = issue,
                        open = open,
                        limit = 25,
                        onToggle = { open = !open },
                        onShowMore = {},
                        state = AppState(),
                        liveTransactions = emptyList(),
                        onAct = {},
                        onOpen = {},
                    )
                }
            }
        }
        composeTestRule.onNodeWithText("Checking your budget…").assertExists()
        composeTestRule.onNodeWithText("Nothing needs attention").assertExists()
        composeTestRule.onNodeWithText("Checked just now").assertExists()
        composeTestRule.onNodeWithText("Show").assertExists()
        composeTestRule.onNodeWithText("1 uncategorized").performClick()
        composeTestRule.onNodeWithText("Hide").assertExists()
        composeTestRule.onNodeWithText("Corner Shop").assertExists()
    }

    @Test
    fun payeeCleanupStatusBadgesRenderBothStates() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    PayeeCleanupStatusBadge(checking = true)
                    PayeeCleanupStatusBadge(checking = false)
                }
            }
        }
        composeTestRule.onNodeWithText("Checking payees…").assertExists()
        composeTestRule.onNodeWithText("No payees look alike.").assertExists()
    }

    @Test
    fun attentionBannerStartupAndAllCaughtUpRender() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    AttentionBanner("Check rules", "2 rules need a look", "Review") {}
                    TransactionReviewScreen(
                        AppState(),
                        navigation,
                        TandemMobileSession(TandemApiClient(), null, { 0L }),
                        emptyList(),
                        null,
                    )
                }
            }
        }
        composeTestRule.onNodeWithText("Check rules").assertExists()
        composeTestRule.onNodeWithText("All caught up").assertExists()
    }

    @Test
    fun startupScreenRendersWithBreathingBrandMark() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                StartupScreen(null) {}
            }
        }
        composeTestRule.onNodeWithContentDescription("Tandem").assertExists()
    }
}
