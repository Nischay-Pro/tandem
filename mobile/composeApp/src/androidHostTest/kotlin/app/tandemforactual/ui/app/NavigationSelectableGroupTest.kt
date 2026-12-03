package app.tandemforactual.ui.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyChild
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class NavigationSelectableGroupTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val isSelectableGroup = SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup)

    @Test
    fun theBottomBarTabsFormOneSelectableGroup() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                BottomNavigation(selected = AppRoute.HOME, selectTab = {})
            }
        }

        composeTestRule.onNode(isSelectableGroup and hasAnyChild(hasText("Home") or hasContentDescription("Home"))).assertExists()
    }

    @Test
    @Config(qualifiers = "w1024dp-h1366dp-xhdpi")
    fun theRailTabsFormOneSelectableGroup() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SideNavigationRail(selected = AppRoute.HOME, selectTab = {}, onOpenMenu = {})
            }
        }

        composeTestRule.onNode(isSelectableGroup and hasAnyChild(hasText("Home") or hasContentDescription("Home"))).assertExists()
        composeTestRule.onNode(isSelectableGroup and hasAnyChild(hasContentDescription("Menu"))).assertDoesNotExist()
    }
}
