package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.formula.FormulaBudget
import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.data.store.FormulaCardDraft
import app.tandemforactual.data.store.FormulaCardMeta
import app.tandemforactual.data.store.formulaNumberFormat
import app.tandemforactual.ui.app.WindowPresets
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.budget.FormulaCardSave
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.reports_formula_added
import app.tandemforactual.ui.generated.resources.reports_formula_deleted
import app.tandemforactual.ui.generated.resources.reports_formula_saved
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = WindowPresets.PHONE)
class FormulaCardEditorTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    /** Keeps cards in memory the way Actual's dashboard table would. */
    private class FakeWrites : FormulaCardWrites {
        val cards = mutableMapOf<String, FormulaCardDraft>()
        val deleted = mutableSetOf<String>()

        override suspend fun save(
            pageId: String,
            cardId: String?,
            draft: FormulaCardDraft,
        ): FormulaCardSave {
            val id = cardId ?: "$pageId-card"
            val previous = cards[id]?.formula
            cards[id] = draft
            return FormulaCardSave(id, cardId == null, previous)
        }

        override suspend fun undoSave(save: FormulaCardSave): Boolean {
            val previous = save.previousMeta
            if (save.added || previous == null) {
                cards.remove(save.cardId)
            } else {
                cards[save.cardId] = cards.getValue(save.cardId).copy(formula = previous)
            }
            return true
        }

        override suspend fun delete(cardId: String): Boolean = deleted.add(cardId)

        override suspend fun restore(cardId: String): Boolean = deleted.remove(cardId)
    }

    private val session = TandemMobileSession(TandemApiClient(), null, { 0L })
    private val writes = FakeWrites()
    private val editor = FormulaCardEditorState()
    private val budget = FormulaBudget(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), "2026-11-21")

    private fun show() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Box(Modifier.fillMaxSize().background(tandemPalette.surface)) {
                    FormulaCardEditorSheet(
                        editor,
                        FormulaEditorContext(
                            writes = writes,
                            loadBudget = { budget },
                            format = formulaNumberFormat(null),
                            displaySettings = null,
                            hideAmounts = false,
                            busy = false,
                            readOnly = false,
                            showUndo = { message, undo -> session.transactions.showUndoNotice(message, "budget", undo) },
                            feedback = {},
                        ),
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun waitForText(text: String) =
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun typeFormula(text: String) =
        composeTestRule.onNode(hasSetTextAction() and hasContentDescription("Formula")).performScrollTo().performTextReplacement(text)

    private fun undoLastNotice() {
        val undo = checkNotNull(session.transactions.undoNotice?.undo)
        runBlocking { undo() }
    }

    @Test
    fun aNewCardPreviewsAsYouTypeAndSavesWithUndo() {
        editor.openNew("main")
        show()
        composeTestRule.onNodeWithText("New formula card").assertExists()
        waitForText("6.00")
        typeFormula("=SUM(2, 3)")
        waitForText("5.00")
        composeTestRule.onNodeWithText("ROUND").performScrollTo().performClick()
        composeTestRule.runOnIdle { assertEquals("=SUM(2, 3)ROUND(", editor.formula.text) }
        typeFormula("=ROUND(7.4)")
        waitForText("7.00")
        composeTestRule.onNode(hasSetTextAction() and hasContentDescription("Name")).performScrollTo().performTextReplacement("Rounded")
        composeTestRule.onNodeWithText("Save").performClick()

        composeTestRule.waitUntil(5_000) { writes.cards.isNotEmpty() }
        assertEquals(FormulaCardDraft("Rounded", "=ROUND(7.4)", emptyList()), writes.cards["main-card"])
        composeTestRule.runOnIdle { assertFalse(editor.open) }
        assertEquals(uiText(Res.string.reports_formula_added), session.transactions.undoNotice?.message)
        undoLastNotice()
        assertTrue(writes.cards.isEmpty())
    }

    @Test
    fun theEditorShowsTheCardsOwnErrors() {
        editor.openNew("main")
        show()
        typeFormula("SUM(1)")
        waitForText("Formula must start with =")
        typeFormula("=1/0")
        waitForText("Formula error: DIV_BY_ZERO")
        typeFormula("")
        composeTestRule.onNodeWithText("QUERY").performScrollTo().performClick()
        composeTestRule.runOnIdle { assertEquals("=QUERY(", editor.formula.text) }
    }

    @Test
    fun editingSavesOverTheCardAndDeletingCanBeUndone() {
        val meta = FormulaCardMeta("Spent", "=1", "", true, null, null)
        val card = BudgetDashboardCard("card-1", "formula-card", "Spent", null, 4, meta, null, null, null, null, null, null)
        writes.cards["card-1"] = FormulaCardDraft("Spent", "=1", emptyList())
        editor.openCard("main", card)
        show()
        composeTestRule.onNodeWithText("Edit formula card").assertExists()
        waitForText("1.00")
        typeFormula("=2")
        waitForText("2.00")
        composeTestRule.onNodeWithText("Save").performClick()
        composeTestRule.waitUntil(5_000) { writes.cards.getValue("card-1").formula == "=2" }
        assertEquals(uiText(Res.string.reports_formula_saved), session.transactions.undoNotice?.message)
        undoLastNotice()
        assertEquals("=1", writes.cards.getValue("card-1").formula)

        composeTestRule.runOnIdle { editor.openCard("main", card) }
        composeTestRule.onNodeWithText("Delete").performClick()
        composeTestRule.waitUntil(5_000) { "card-1" in writes.deleted }
        composeTestRule.runOnIdle { assertFalse(editor.open) }
        assertEquals(uiText(Res.string.reports_formula_deleted), session.transactions.undoNotice?.message)
        undoLastNotice()
        assertTrue(writes.deleted.isEmpty())
    }
}
