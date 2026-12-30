package app.tandemforactual.ui

import app.tandemforactual.ui.feature.rules.PreviewWords
import app.tandemforactual.ui.feature.rules.RuleActionDraft
import app.tandemforactual.ui.feature.rules.RuleActionKind
import app.tandemforactual.ui.feature.rules.RuleDraft
import app.tandemforactual.ui.feature.rules.previewedChanges
import kotlin.test.Test
import kotlin.test.assertEquals

class RulePreviewChangesTest {
    @Test
    fun theLastActionForAFieldIsPreviewedAsActualAppliesIt() {
        val draft =
            RuleDraft(
                actions =
                    listOf(
                        RuleActionDraft(RuleActionKind.SET_CATEGORY, id = "groceries"),
                        RuleActionDraft(RuleActionKind.SET_NOTES, text = "weekly"),
                        RuleActionDraft(RuleActionKind.SET_PAYEE, id = "costco"),
                        RuleActionDraft(RuleActionKind.SET_PAYEE, id = "market"),
                    ),
            )

        assertEquals(listOf("groceries", "market"), draft.previewedChanges().map { it.id })
    }

    @Test
    fun onlyAnEmptyFieldIsSaidToHaveNoPayee() {
        val words = PreviewWords("Market", "No payee", "Already Market", "{from} → Market", "{from}")

        assertEquals("No payee → Market", words.changeFrom(null, "market", null))
        assertEquals("Costco → Market", words.changeFrom("costco", "market", "Costco"))
        assertEquals("Already Market", words.changeFrom("market", "market", "Market"))
        assertEquals("Market", words.changeFrom("to-savings", "market", null))
    }

    @Test
    fun anActionWithNothingChosenIsNotPreviewed() {
        val draft =
            RuleDraft(
                actions = listOf(RuleActionDraft(RuleActionKind.SET_PAYEE), RuleActionDraft(RuleActionKind.SET_ACCOUNT, id = "checking")),
            )

        assertEquals(listOf("checking"), draft.previewedChanges().map { it.id })
    }
}
