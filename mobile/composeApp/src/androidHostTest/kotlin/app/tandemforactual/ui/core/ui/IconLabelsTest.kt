package app.tandemforactual.ui.core.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class IconLabelsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun everyBuiltInSymbolHasATranslatableName() {
        assertTrue((categoryIconLibrary + accountIconLibrary).all { iconChoiceLabel(it.key) != null && it.labelRes != null })
        assertEquals(null, iconChoiceLabel("thesvg:netflix"))
    }

    @Test
    fun savedSymbolsShowTheirNameNotTheirKey() {
        var texts = emptyList<String>()
        composeTestRule.setContent {
            texts = listOf("Groceries", "piggy-bank", "Food", "thesvg:netflix", "Rocket").map { iconChoiceText(it) }
        }
        composeTestRule.waitForIdle()

        assertEquals(listOf("Groceries", "Piggy bank", "Food", "Brand logo", "Rocket"), texts)
    }
}
