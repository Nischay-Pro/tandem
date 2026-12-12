package app.tandemforactual.ui.design.sheets

import android.view.Window
import androidx.compose.material.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.window.DialogWindowProvider
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SheetBackdropTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun theDialogWindowDoesNotDimSoTheSheetsOwnBackdropCanFade() {
        var window: Window? = null
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TandemTaskSheet(visible = true, onDismissRequest = {}, onDismissed = {}) {
                    val view = LocalView.current
                    SideEffect {
                        window =
                            generateSequence(view.parent) { it.parent }
                                .filterIsInstance<DialogWindowProvider>()
                                .firstOrNull()
                                ?.window
                    }
                    Text("Sheet body")
                }
            }
        }
        composeTestRule.waitForIdle()

        assertEquals(0f, assertNotNull(window).attributes.dimAmount)
    }
}
