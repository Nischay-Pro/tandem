package app.tandemforactual.ui.feature.auth

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class UnlockShortWindowTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    @Config(qualifiers = "w360dp-h300dp-xhdpi")
    fun thePasswordAndUnlockAreReachableAboveTheKeyboard() = everythingIsReachable(fontScale = 1f)

    @Test
    @Config(qualifiers = "w360dp-h300dp-xhdpi")
    fun theyAreReachableWithVeryLargeText() = everythingIsReachable(fontScale = 2f)

    @Test
    @Config(qualifiers = "w360dp-h800dp-xhdpi")
    fun aTallWindowKeepsThePicture() {
        show(fontScale = 1f)

        composeTestRule.onNodeWithTag(LOCK_PICTURE_TAG).assertExists()
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-xhdpi")
    fun veryLargeTextDropsThePictureEvenInATallWindow() {
        show(fontScale = 2f)

        composeTestRule.onNodeWithTag(LOCK_PICTURE_TAG).assertDoesNotExist()
    }

    private fun everythingIsReachable(fontScale: Float) {
        show(fontScale)

        composeTestRule.onNodeWithTag(LOCK_PICTURE_TAG).assertDoesNotExist()
        composeTestRule.onNodeWithText("Unlock your budget.").performScrollTo().assertIsDisplayed()
        composeTestRule.onNode(hasSetTextAction()).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Unlock").performScrollTo().assertIsDisplayed()
    }

    private fun show(fontScale: Float) {
        val state =
            AppState().apply {
                selectedBudgetId = "home"
                selectedBudget = "Household"
                selectedBudgetEncrypted = true
            }
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    EncryptedBudgetUnlock(
                        state,
                        TandemMobileSession(TandemApiClient(), null, { 1_000L }),
                        authenticator = null,
                        vault = null,
                        AppLockState { 0L },
                        appInForeground = true,
                        onChooseBudget = {},
                        onUnlocked = {},
                    )
                }
            }
        }
    }
}
