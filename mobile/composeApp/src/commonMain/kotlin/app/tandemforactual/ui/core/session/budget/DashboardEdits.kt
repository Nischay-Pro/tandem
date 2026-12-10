package app.tandemforactual.ui.core.session.budget

import app.tandemforactual.api.client.addBudgetFormulaCard
import app.tandemforactual.api.client.deleteBudgetDashboardCard
import app.tandemforactual.api.client.restoreBudgetDashboardCard
import app.tandemforactual.api.client.restoreBudgetDashboardCardMeta
import app.tandemforactual.api.client.saveBudgetFormulaCard
import app.tandemforactual.data.store.FormulaCardDraft
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_formula_card_delete_failed
import app.tandemforactual.ui.generated.resources.session_formula_card_save_failed

/** What a formula card save did: the card's id, and for an edit the settings it replaced, so it can be undone. */
internal data class FormulaCardSave(
    val cardId: String,
    val added: Boolean,
    val previousMeta: String?,
)

/** Adds a formula card to the end of dashboard [pageId], or saves card [cardId]; null when it was refused or couldn't be sent. */
internal suspend fun BudgetEdits.saveFormulaCard(
    budgetId: String,
    pageId: String,
    cardId: String?,
    draft: FormulaCardDraft,
    encryptionPassword: String?,
): FormulaCardSave? {
    var save: FormulaCardSave? = null
    val done =
        host.feedback.performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_formula_card_save_failed)) {
            save =
                if (cardId == null) {
                    FormulaCardSave(host.apiClient.addBudgetFormulaCard(budgetId, pageId, draft, encryptionPassword), true, null)
                } else {
                    FormulaCardSave(cardId, false, host.apiClient.saveBudgetFormulaCard(budgetId, cardId, draft, encryptionPassword))
                }
        }
    return save.takeIf { done }
}

/** Takes a save back: a new card is removed and an edited one gets its earlier settings. */
internal suspend fun BudgetEdits.undoFormulaCardSave(
    budgetId: String,
    save: FormulaCardSave,
    encryptionPassword: String?,
): Boolean =
    host.feedback.performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_formula_card_save_failed)) {
        if (save.added) {
            host.apiClient.deleteBudgetDashboardCard(budgetId, save.cardId, encryptionPassword)
        } else {
            host.apiClient.restoreBudgetDashboardCardMeta(budgetId, save.cardId, save.previousMeta, encryptionPassword)
        }
    }

internal suspend fun BudgetEdits.deleteDashboardCard(
    budgetId: String,
    cardId: String,
    encryptionPassword: String?,
): Boolean =
    host.feedback.performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_formula_card_delete_failed)) {
        host.apiClient.deleteBudgetDashboardCard(budgetId, cardId, encryptionPassword)
    }

internal suspend fun BudgetEdits.restoreDashboardCard(
    budgetId: String,
    cardId: String,
    encryptionPassword: String?,
): Boolean =
    host.feedback.performBudgetAction(budgetId, encryptionPassword, uiText(Res.string.session_formula_card_delete_failed)) {
        host.apiClient.restoreBudgetDashboardCard(budgetId, cardId, encryptionPassword)
    }
