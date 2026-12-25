package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.budget.CategoryLearningSettings
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_learning_save_failed
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CategoryLearningSettingsTest {
    private var saves = true
    private val messages = mutableListOf<UiText>()
    private val settings =
        CategoryLearningSettings(TandemApiClient()) { _, _, message, _ ->
            messages += message
            saves
        }

    @Test
    fun aSavedBudgetSwitchIsKeptForThatBudgetOnly(): Unit =
        runBlocking {
            assertNull(settings.enabledForBudget("budget-1"))

            assertTrue(settings.setEnabled("budget-1", false, null))

            assertEquals(false, settings.enabledForBudget("budget-1"))
            assertNull(settings.enabledForBudget("budget-2"))
        }

    @Test
    fun aFailedBudgetSaveLeavesTheSwitchAsItWasAndSaysSo(): Unit =
        runBlocking {
            settings.setEnabled("budget-1", true, null)
            saves = false

            assertFalse(settings.setEnabled("budget-1", false, null))

            assertEquals(true, settings.enabledForBudget("budget-1"))
            assertEquals(uiText(Res.string.session_learning_save_failed), messages.last())
        }

    @Test
    fun aPayeeSwitchIsKeptPerPayeeAndAFailedSaveLeavesItAlone(): Unit =
        runBlocking {
            assertNull(settings.payeeLearns("budget-1", "payee-bakery"))

            assertTrue(settings.setPayee("budget-1", "payee-bakery", false, null))
            saves = false
            assertFalse(settings.setPayee("budget-1", "payee-bakery", true, null))

            assertEquals(false, settings.payeeLearns("budget-1", "payee-bakery"))
            assertNull(settings.payeeLearns("budget-1", "payee-pharmacy"))
            assertEquals(uiText(Res.string.session_learning_save_failed), messages.last())
        }
}
