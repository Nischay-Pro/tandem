package app.tandemforactual.ui.feature.schedules

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.ui.core.IS_OPERATOR
import app.tandemforactual.ui.core.LOCAL_PAYEE_ID_PREFIX
import app.tandemforactual.ui.core.session.newDatabase
import app.tandemforactual.ui.core.session.seedOwnedBudget
import app.tandemforactual.ui.core.session.signedOutSession
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.schedules.components.ScheduleDraftValues
import app.tandemforactual.ui.feature.schedules.components.ScheduleEditDraft
import app.tandemforactual.ui.feature.schedules.components.ScheduleFormActions
import app.tandemforactual.ui.feature.schedules.components.ScheduleFormOptions
import app.tandemforactual.ui.feature.schedules.components.rememberScheduleFormSlots
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2000dp")
class ScheduleFormPayeeTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val database: TandemDatabase = newDatabase()
    private var saved = 0

    @After
    fun closeDatabase() = database.close()

    @Test
    fun anUnknownPayeeIsAddedFromThePickerAndTheFormSavesWithIt() {
        runBlocking { seedOwnedBudget(database, emptyList()) }
        val session = signedOutSession(database)
        val state = AppState().apply { selectedBudgetId = "budget-1" }
        val draft = ScheduleEditDraft(ScheduleDraftValues(date = "2026-03-01", amountRule = IS_OPERATOR))
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val form =
                    rememberScheduleFormSlots(
                        state,
                        session,
                        draft,
                        ScheduleFormOptions(emptyList(), listOf("p1" to "Landlord"), emptyList()),
                        ScheduleFormActions("Save schedule") { saved += 1 },
                    )
                form.provide {
                    Column {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { form.body() }
                        form.footer {}
                    }
                }
            }
        }
        composeTestRule.onNodeWithContentDescription("Payee", substring = true).performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("Find payee").performTextInput("Gym")
        composeTestRule.onNodeWithText("Add Gym").performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitUntil(5_000) { draft.payeeIdDraft.isNotEmpty() }
        assertTrue(draft.payeeIdDraft.startsWith(LOCAL_PAYEE_ID_PREFIX), draft.payeeIdDraft)
        composeTestRule.onNodeWithContentDescription("Save schedule").performClick()
        assertEquals(1, saved)
    }
}
