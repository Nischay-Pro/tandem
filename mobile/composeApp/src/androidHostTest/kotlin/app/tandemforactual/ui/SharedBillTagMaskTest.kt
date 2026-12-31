@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.SharedBillMember
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.sharedbills.TaggingRulesCard
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SharedBillTagMaskTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aHiddenBillsTagIsHiddenTooAlsoFromScreenReaders() {
        val session = TandemMobileSession(TandemApiClient(), null, { 0L })
        val member = SharedBillMember("Sam", "sam", 3_000, "Zelle from Sam")
        val bill = SharedBill("bill-1", "Family phone plan", "family-phone-plan", listOf(member), startMonth = "2026-11")
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalMaskNames provides true) {
                    TaggingRulesCard(AppState(), session, bill, {}) {}
                }
            }
        }

        composeTestRule.onNodeWithText("family-phone-plan", substring = true, useUnmergedTree = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Actual rules add #•••••", substring = true).assertExists()
    }
}
