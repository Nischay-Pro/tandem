package app.tandemforactual.ui.core.state

import app.tandemforactual.ui.core.EMPTY_JSON_OBJECT

/** Forgets every setting that names a budget, or an account, category or photo in one. How the app looks and works stays. */
internal fun AppState.clearErasedBudgets() {
    clearBudgetSession()
    accountPhotos = emptyMap()
    automationBudgets = ""
    backupLogJson = ""
    defaultTransactionAccountId = ""
    encryptedPassword = ""
    experienceSettingsJson = EMPTY_JSON_OBJECT
    lastTransactionAccountId = ""
    reportsViews = ""
    statementCsvMappingsJson = ""
    walletCardAccounts = ""
    watchSettings = watchSettings.copy(pinnedCategoryIds = emptyList())
}
