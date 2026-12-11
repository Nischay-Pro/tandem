package app.tandemforactual.api.client

import app.tandemforactual.data.actual.addFormulaCard
import app.tandemforactual.data.actual.deleteDashboardCard
import app.tandemforactual.data.actual.restoreDashboardCard
import app.tandemforactual.data.actual.restoreDashboardCardMeta
import app.tandemforactual.data.actual.saveFormulaCard
import app.tandemforactual.data.store.FormulaCardDraft

/** Adds a formula card at the end of the dashboard [pageId] and returns its id. */
suspend fun TandemApiClient.addBudgetFormulaCard(
    budgetId: String,
    pageId: String,
    draft: FormulaCardDraft,
    encryptionPassword: String?,
): String = edit(budgetId, encryptionPassword) { it.addFormulaCard(pageId, draft) }

/** Saves a formula card's name, formula and queries, and returns the settings it replaced, for undo. */
suspend fun TandemApiClient.saveBudgetFormulaCard(
    budgetId: String,
    cardId: String,
    draft: FormulaCardDraft,
    encryptionPassword: String?,
): String? = edit(budgetId, encryptionPassword) { it.saveFormulaCard(cardId, draft) }

suspend fun TandemApiClient.restoreBudgetDashboardCardMeta(
    budgetId: String,
    cardId: String,
    meta: String?,
    encryptionPassword: String?,
) = edit(budgetId, encryptionPassword) { it.restoreDashboardCardMeta(cardId, meta) }

suspend fun TandemApiClient.deleteBudgetDashboardCard(
    budgetId: String,
    cardId: String,
    encryptionPassword: String?,
) = edit(budgetId, encryptionPassword) { it.deleteDashboardCard(cardId) }

suspend fun TandemApiClient.restoreBudgetDashboardCard(
    budgetId: String,
    cardId: String,
    encryptionPassword: String?,
) = edit(budgetId, encryptionPassword) { it.restoreDashboardCard(cardId) }
