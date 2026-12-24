package app.tandemforactual.ui.core.state

import app.tandemforactual.data.store.WatchSettings
import app.tandemforactual.ui.core.EMPTY_JSON_OBJECT
import app.tandemforactual.ui.core.session.AutomaticBackupSettings
import app.tandemforactual.ui.core.session.planning.PlanningSyncBackend

/**
 * Forgets every setting that names a budget, or an account, category or photo in one, which budgets open with biometrics,
 * and everything that would act on the next person's budgets: the last exchange-rate check, backups and planning sync to
 * the last person's folder, automation, the watch and amounts on widgets. The choices for online features go too, so setup
 * asks again. How the app looks stays.
 */
internal fun AppState.clearErasedBudgets() {
    clearBudgetSession()
    accountPhotos = emptyMap()
    automaticBackup = AutomaticBackupSettings()
    automaticBackupLastRun = null
    automaticBackupLastMade = null
    automaticBackupLastDestination = null
    automaticBackupResult = null
    automationBudgets = ""
    automationReadsEnabled = false
    automationReviewFirst = false
    automationWritesEnabled = false
    backupLogJson = EMPTY_JSON_OBJECT
    biometricBudgetIds = emptySet()
    bankIconsEnabled = false
    connectionsAsked = false
    cryptoPricesEnabled = false
    defaultTransactionAccountId = ""
    encryptedPassword = ""
    encryptedWidgetAmounts = false
    exchangeRateFetching = exchangeRateFetching.copy(enabled = false, checked = "", fetchedOn = "", error = "")
    experienceSettingsJson = EMPTY_JSON_OBJECT
    hasCompletedSyncOnboarding = false
    investmentPricesEnabled = false
    lastTransactionAccountId = ""
    notificationCaptureApps = ""
    notificationCaptureEnabled = false
    planningInputsByBudget = emptyMap()
    planningSyncBackend = PlanningSyncBackend.GATEWAY
    planningSyncFolder = null
    planningSyncFolderLabel = null
    reportsViews = ""
    statementCsvMappingsJson = ""
    walletCardAccounts = ""
    watchSettings = WatchSettings()
}
