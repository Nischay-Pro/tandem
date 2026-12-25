package app.tandemforactual.wear.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.navigation.NavHostController
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LeaveQuickAddTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val steps = listOf("add/amount", "add/category", "add/payee", "add/confirm")

    private fun assertGoesBackToTheGlanceAfterAnUnlinkFrom(route: String) {
        var unlinked by mutableStateOf(false)
        val draft = QuickAddDraft().also { it.categoryId = "category-1" }
        lateinit var controller: NavHostController
        composeTestRule.setContent {
            controller = rememberSwipeDismissableNavController()
            LeaveQuickAddWhenUnlinked(unlinked, controller, draft, 2)
            SwipeDismissableNavHost(controller, startDestination = "glance") {
                composable("glance") {}
                steps.forEach { step -> composable(step) {} }
            }
        }
        composeTestRule.runOnIdle { controller.navigate(route) }
        composeTestRule.runOnIdle { unlinked = true }
        composeTestRule.waitForIdle()
        assertEquals(null, draft.categoryId)
        assertEquals("glance", composeTestRule.runOnIdle { controller.currentBackStackEntry?.destination?.route })
    }

    @Test
    fun theAmountStepGoesBackToTheGlanceWhenTheWatchIsUnlinked() = assertGoesBackToTheGlanceAfterAnUnlinkFrom("add/amount")

    @Test
    fun theCategoryStepGoesBackToTheGlanceWhenTheWatchIsUnlinked() = assertGoesBackToTheGlanceAfterAnUnlinkFrom("add/category")

    @Test
    fun thePayeeStepGoesBackToTheGlanceWhenTheWatchIsUnlinked() = assertGoesBackToTheGlanceAfterAnUnlinkFrom("add/payee")

    @Test
    fun theConfirmStepGoesBackToTheGlanceWhenTheWatchIsUnlinked() = assertGoesBackToTheGlanceAfterAnUnlinkFrom("add/confirm")
}
