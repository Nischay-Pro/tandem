package app.tandemforactual.ui.feature.rules

import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.rules_payee_filter
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class RuleSearchTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun searchMatchesTranslatedRuleTextOnTheFirstComposition() {
        val coffee = RuleSummary("coffee", uiText(Res.string.rules_payee_filter, "Market"), "Set category".asUiText(), null)
        val rent = RuleSummary("rent", "Amount is 1200".asUiText(), "Set category".asUiText(), null)
        val firstResults = mutableListOf<List<RuleSummary>>()

        composeTestRule.setContent {
            val matches = rememberMatchingRules(listOf(coffee, rent), "payee: mar")
            if (firstResults.isEmpty()) firstResults += matches
        }
        composeTestRule.waitForIdle()

        assertEquals(listOf(listOf(coffee)), firstResults)
    }
}
