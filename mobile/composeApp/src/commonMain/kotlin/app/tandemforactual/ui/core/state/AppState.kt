package app.tandemforactual.ui.core.state

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import app.tandemforactual.api.client.TrustedCertificates
import app.tandemforactual.data.planning.MONTH_START_DAY_KEY
import app.tandemforactual.data.planning.MONTH_START_PREVIOUS_WORKING_DAY_KEY
import app.tandemforactual.data.planning.MonthStart
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.data.store.NotificationPolicy
import app.tandemforactual.data.store.WatchSettings
import app.tandemforactual.ui.core.ACCENT_KEY
import app.tandemforactual.ui.core.ACTUAL_UNSUPPORTED_KEY
import app.tandemforactual.ui.core.BACKGROUND_SYNC_ENABLED_KEY
import app.tandemforactual.ui.core.BIOMETRIC_LOCK_ENABLED_KEY
import app.tandemforactual.ui.core.BUDGET_CATEGORY_STYLE_KEY
import app.tandemforactual.ui.core.COMFORTABLE_HOME_LAYOUT
import app.tandemforactual.ui.core.CONFLICT_REVIEW_ALERTS_KEY
import app.tandemforactual.ui.core.EMPTY_JSON_OBJECT
import app.tandemforactual.ui.core.ENCRYPTED_WIDGET_AMOUNTS_KEY
import app.tandemforactual.ui.core.HAS_COMPLETED_SYNC_ONBOARDING_KEY
import app.tandemforactual.ui.core.LAST_TRANSACTION_ACCOUNT_ID_KEY
import app.tandemforactual.ui.core.MENU_PINS_UNSET
import app.tandemforactual.ui.core.MONTHS_PER_YEAR
import app.tandemforactual.ui.core.PINNED_CATEGORY_IDS_KEY
import app.tandemforactual.ui.core.PRIVACY_MODE_ENABLED_KEY
import app.tandemforactual.ui.core.READ_ONLY_MODE_KEY
import app.tandemforactual.ui.core.REDUCE_MOTION_MODE_KEY
import app.tandemforactual.ui.core.REDUCE_MOTION_ON
import app.tandemforactual.ui.core.REDUCE_MOTION_OVERRIDE_KEY
import app.tandemforactual.ui.core.REJECTED_EDIT_ALERTS_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_ENCRYPTED_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_ID_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_KEY
import app.tandemforactual.ui.core.SERVER_URL_KEY
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.SYNC_NETWORK_KEY
import app.tandemforactual.ui.core.SYNC_ON_OPEN_KEY
import app.tandemforactual.ui.core.SYNC_REMINDERS_KEY
import app.tandemforactual.ui.core.THEME_KEY
import app.tandemforactual.ui.core.automation.AutomationAccess
import app.tandemforactual.ui.core.automation.AutomationBudgets
import app.tandemforactual.ui.core.automation.NotificationCapture
import app.tandemforactual.ui.core.automation.WalletCards
import app.tandemforactual.ui.core.format.currentMonthId
import app.tandemforactual.ui.core.format.currentMonthLabel
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.platformTodayIsoDate
import app.tandemforactual.ui.core.platform.PickedStatementFile
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.search.ActivitySortOrder
import app.tandemforactual.ui.core.security.AppLockDelay
import app.tandemforactual.ui.core.session.SyncNetwork
import app.tandemforactual.ui.core.session.planning.ExchangeRateFetching
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.ThemeMode

internal fun AppState.restorePendingBudgetSelectionOrigin(): Boolean {
    val origin = pendingBudgetSelectionOrigin ?: return false
    selectedBudget = origin.name
    selectedBudgetId = origin.budgetId
    selectedBudgetEncrypted = origin.isEncrypted
    encryptedPassword = ""
    budgetDisplaySettings = null
    pendingBudgetSelectionOrigin = null
    return true
}

private const val ACCOUNT_PHOTO_PREFIX = "accountPhoto:"

private const val MIN_REPORT_RANGE_MONTHS = 3
private const val MAX_REPORT_RANGE_MONTHS = MONTHS_PER_YEAR

internal fun Map<String, String>.restoredBoolean(
    key: String,
    current: Boolean,
): Boolean = this[key]?.toBooleanStrictOrNull() ?: current

private fun Map<String, String>.restoredString(
    key: String,
    current: String,
): String = this[key] ?: current

private fun AppState.budgetSessionSettings(): Map<String, String> =
    mapOf(
        SELECTED_BUDGET_KEY to selectedBudget,
        SELECTED_BUDGET_ID_KEY to selectedBudgetId,
        SELECTED_BUDGET_ENCRYPTED_KEY to selectedBudgetEncrypted.toString(),
        SERVER_URL_KEY to serverUrl,
        "cachedBudgetCatalogJson" to cachedBudgetCatalogJson,
        "reportsMonthId" to reportsMonthId,
        "selectedReportKindName" to selectedReportKindName,
        "reportsBudgetId" to reportsBudgetId,
        "reportsPeriodMode" to reportsPeriodMode,
        "reportsRangeMonths" to reportsRangeMonths.toString(),
        "reportsRangePreset" to reportsRangePreset,
        "reportsNetWorthRange" to reportsNetWorthRange,
        "reportsViewLegend" to reportsViewLegend.toString(),
        "reportsViewLabels" to reportsViewLabels.toString(),
        "budgetTemplatesJson" to budgetTemplatesJson,
        "statementCsvMappingsJson" to statementCsvMappingsJson,
        REDUCE_MOTION_MODE_KEY to (reduceMotionOverride?.let { if (it) REDUCE_MOTION_ON else REDUCE_MOTION_OFF } ?: "system"),
        "appLanguage" to appLanguage,
    )

private fun AppState.restoreBudgetSession(saved: Map<String, String>) {
    selectedBudget = saved.restoredString(SELECTED_BUDGET_KEY, selectedBudget)
    selectedBudgetId = saved.restoredString(SELECTED_BUDGET_ID_KEY, selectedBudgetId)
    selectedBudgetEncrypted = saved.restoredBoolean(SELECTED_BUDGET_ENCRYPTED_KEY, selectedBudgetEncrypted)
    serverUrl =
        saved[SERVER_URL_KEY]
            ?.takeUnless { it.trim().equals("https://budget.example.com", ignoreCase = true) }
            ?: serverUrl
    cachedBudgetCatalogJson = saved.restoredString("cachedBudgetCatalogJson", cachedBudgetCatalogJson)
    reportsMonthId = saved.restoredString("reportsMonthId", reportsMonthId)
    selectedReportKindName = saved.restoredString("selectedReportKindName", selectedReportKindName)
    reportsBudgetId = saved.restoredString("reportsBudgetId", reportsBudgetId)
    reportsPeriodMode = saved.restoredString("reportsPeriodMode", reportsPeriodMode)
    reportsRangeMonths =
        saved["reportsRangeMonths"]?.toIntOrNull()?.coerceIn(MIN_REPORT_RANGE_MONTHS, MAX_REPORT_RANGE_MONTHS) ?: reportsRangeMonths
    reportsRangePreset = saved.restoredString("reportsRangePreset", reportsRangePreset)
    reportsNetWorthRange = saved.restoredString("reportsNetWorthRange", reportsNetWorthRange)
    reportsViewLegend = saved.restoredBoolean("reportsViewLegend", reportsViewLegend)
    reportsViewLabels = saved.restoredBoolean("reportsViewLabels", reportsViewLabels)
    budgetTemplatesJson = saved.restoredString("budgetTemplatesJson", budgetTemplatesJson)
    statementCsvMappingsJson = saved.restoredString("statementCsvMappingsJson", statementCsvMappingsJson)
}

private fun AppState.restoreDeviceHistory(saved: Map<String, String>) {
    unlockFailureCount = saved["unlockFailureCount"]?.toIntOrNull()?.coerceAtLeast(0) ?: unlockFailureCount
    localServerUrl = saved.restoredString("localServerUrl", localServerUrl)
    lastTransactionAccountId = saved.restoredString(LAST_TRANSACTION_ACCOUNT_ID_KEY, lastTransactionAccountId)
    recentServerUrls = saved.restoredString("recentServerUrls", recentServerUrls)
    unlockRetryAtEpochMillis = saved["unlockRetryAtEpochMillis"]?.toLongOrNull()?.coerceAtLeast(0L) ?: unlockRetryAtEpochMillis
}

internal class AppState :
    NotificationSettings by NotificationSettingsState(),
    SyncSettings by SyncSettingsState() {
    var theme by mutableStateOf(ThemeMode.SYSTEM)
    var accent by mutableStateOf(AccentChoice.ACTUAL_PURPLE)
    var selectedBudget by mutableStateOf("")
    var selectedBudgetId by mutableStateOf("")
    var selectedJurisdictionPeriodId by mutableStateOf("")
    var selectedBudgetEncrypted by mutableStateOf(false)
    var pendingBudgetSelectionOrigin by mutableStateOf<BudgetSelectionSnapshot?>(null)
    var budgetSwitchSplashId by mutableStateOf<String?>(null)
    var cachedBudgetCatalogJson by mutableStateOf("")
    var budgetDisplaySettings by mutableStateOf<BudgetDisplaySettings?>(null)
    var selectedMonth by mutableStateOf(currentMonthLabel())
    var selectedMonthId by mutableStateOf(currentMonthId())
    var isBudgetMonthPickerOpen by mutableStateOf(false)
    var accountsSearchExpanded by mutableStateOf(false)
    var accountsRequestedAction by mutableStateOf<String?>(null)
    var menuOpen by mutableStateOf(false)
    var receiptScanRequested by mutableStateOf(false)
    var recoveryKeyRequest by mutableStateOf<RecoveryKeyRequest?>(null)
    var recoveryKeyNoticeSnoozed by mutableStateOf(emptySet<String>())
    var pendingReceiptPhoto by mutableStateOf<String?>(null)
    var pendingOrderText by mutableStateOf<String?>(null)
    var pendingStatementFile by mutableStateOf<PickedStatementFile?>(null)
    var choosingStatementAccount by mutableStateOf(false)
    var statementPickAccountId by mutableStateOf<String?>(null)
    var reportsMonthId by mutableStateOf(currentMonthId())
    var selectedReportKindName by mutableStateOf(ReportKind.SPENDING_BY_CATEGORY.name)
    var reportsBudgetId by mutableStateOf("")
    var reportsPeriodMode by mutableStateOf(ReportPeriodMode.MONTH.name)
    var reportsRangeMonths by mutableStateOf(6)
    var reportsRangePreset by mutableStateOf(ReportRangePreset.LAST_6_MONTHS.name)
    var reportsNetWorthRange by mutableStateOf(ReportRangePreset.ALL_TIME.name)

    /** Actual's device-wide custom report switches for the chart legend and value labels. */
    var reportsViewLegend by mutableStateOf(false)
    var reportsViewLabels by mutableStateOf(false)
    var activitySearchQuery by mutableStateOf("")
    var activitySearchFocusRequest by mutableStateOf(0)
    var activitySearchFocusHandled = 0
    var activitySelecting by mutableStateOf(false)
    var activitySearchFilters by mutableStateOf<List<ActivitySearchFilter>>(emptyList())
    var budgetTemplatesJson by mutableStateOf("")
    var statementCsvMappingsJson by mutableStateOf("")
    var activitySortOrder by mutableStateOf(ActivitySortOrder.NEWEST_FIRST)
    var activitySearchCache: ActivitySearchCache? = null
    var activitySearchResultCache: ActivitySearchResultCache? = null
    var selectedAccountId by mutableStateOf("")
    var selectedCategoryGroupId by mutableStateOf("")
    var selectedCategoryId by mutableStateOf("")
    var pendingScheduleToOpenId by mutableStateOf<String?>(null)
    var pendingScheduleEditId by mutableStateOf<String?>(null)
    var pendingScheduleSeed by mutableStateOf<ScheduleSeed?>(null)
    var categoryEditRequested by mutableStateOf(false)
    var categoryMoveMoneyRequest by mutableStateOf<MoveMoneyRequest?>(null)
    var budgetSheetRequest by mutableStateOf<BudgetSheetRequest?>(null)
    var selectedTransactionRecordId by mutableStateOf("")
    var selectedCustomReportId by mutableStateOf("")
    var selectedCustomReportName by mutableStateOf("")
    var selectedSharedBillId by mutableStateOf("")
    var selectedSharedBillMemberTag by mutableStateOf("")
    var selectedTransactionAccountId by mutableStateOf("")
    var selectedTransactionPayeeId by mutableStateOf("")
    var selectedTransactionCategoryId by mutableStateOf("")
    var selectedTransactionDate by mutableStateOf("")
    var selectedTransactionAccountName by mutableStateOf("")
    var selectedTransactionPayeeName by mutableStateOf("")
    var selectedTransactionCategoryName by mutableStateOf("")
    var selectedConflictOperationId by mutableStateOf("")
    var ruleEditorRuleId by mutableStateOf<String?>(null)
    var unsavedChangesRoute by mutableStateOf<AppRoute?>(null)
    var rulesReferenceFilter by mutableStateOf<RulesReferenceFilter?>(null)
    var pointerInputSequence by mutableStateOf(0)
    var serverUrl by mutableStateOf("")

    /** Custom headers as typed while signing in. Kept with the saved sign-in once it works, never in settings. */
    var serverHeaders by mutableStateOf("")
    var recentServerUrls by mutableStateOf("")
    var actualPassword by mutableStateOf("")

    /** The sign-in field holds an API key from Actual instead of the server password. */
    var signInWithApiKey by mutableStateOf(false)
    var encryptedPassword by mutableStateOf("")
    var transactionAmount by mutableStateOf(formatAmount(0))
    var transactionAccount by mutableStateOf("")
    var newTransactionAccountId by mutableStateOf("")
    var lastTransactionAccountId by mutableStateOf("")
    var newTransactionInitialAccountId by mutableStateOf("")
    var newTransactionInitialAccountName by mutableStateOf("")
    var transactionPayee by mutableStateOf("")
    var newTransactionPayeeId by mutableStateOf("")
    var transactionCategory by mutableStateOf("")
    var newTransactionCategoryId by mutableStateOf("")
    var transactionDate by mutableStateOf(formatLiveDate(platformTodayIsoDate()))
    var newTransactionInitialDate by mutableStateOf("")
    var transactionsAddedInARow by mutableStateOf(0)
    var transactionType by mutableStateOf(SPENDING)
    var transactionNotes by mutableStateOf("")
    var transactionSplit by mutableStateOf<TransactionSplitDraft?>(null)

    /** The receipt photo scanned into the new transaction, kept with it once it's saved. */
    var transactionReceiptPhoto by mutableStateOf<ByteArray?>(null)

    /** The split the edit form opened with, or null when the transaction being edited wasn't split. */
    var selectedTransactionSplit by mutableStateOf<TransactionSplitDraft?>(null)
    var selectedTransactionAmountMinor by mutableStateOf<Long?>(null)
    var selectedTransactionNotes by mutableStateOf("")
    var selectedTransactionIsLive by mutableStateOf(false)
    var selectedTransactionIsTransfer by mutableStateOf(false)
    var conflictChoice by mutableStateOf("")
    var backgroundStyle by mutableStateOf("Solid surface")
    var workspace by mutableStateOf(Workspace())
    val listPaneFractionState = mutableStateOf<Float?>(null)
    var listPaneFraction by listPaneFractionState
    var homeLayout by mutableStateOf(COMFORTABLE_HOME_LAYOUT)
    var budgetCategoryStyle by mutableStateOf(BudgetCategoryStyle.ROWS)

    /** Photos chosen as account icons, kept on this device only: Base64 JPEG by "budget id/account id". */
    var accountPhotos by mutableStateOf<Map<String, String>>(emptyMap())

    /** The day of the month reports and insights start each month on, such as payday; 1 is the calendar month. */
    var monthStartDay by mutableStateOf(1)

    /** Whether a month that would start on a weekend starts on the Friday before. */
    var monthStartPreviousWorkingDay by mutableStateOf(false)

    val monthStart: MonthStart get() = MonthStart(monthStartDay.coerceIn(1, MonthStart.MAX_DAY), monthStartPreviousWorkingDay)

    /** Whether the budget leaves out categories whose money has all been spent this month. */
    var budgetHideSpentCategories by mutableStateOf(false)

    /** Whether category amounts are green or red for what's left or overspent; plain text when off. */
    var budgetStatusColors by mutableStateOf(true)

    /** Whether each category group's header shows its totals. */
    var budgetGroupTotals by mutableStateOf(true)

    /** The sort the accounts are in right now, or null after they were arranged by hand. */
    var accountsActiveSort by mutableStateOf<AccountSort?>(null)
    var privacyModeEnabled by mutableStateOf(false)

    /** Whether linked banks' icons are downloaded from their own websites. */
    var bankIconsEnabled by mutableStateOf(false)

    /** Whether holdings' prices are looked up by ticker. */
    var investmentPricesEnabled by mutableStateOf(false)

    /** Whether crypto holdings' prices are looked up on CoinLore. */
    var cryptoPricesEnabled by mutableStateOf(false)

    /** Whether a two-finger double tap anywhere turns Hide budget amounts on or off. */
    var hideAmountsGesture by mutableStateOf(false)

    /** Whether shaking the phone turns Hide budget amounts on or off. */
    var hideAmountsShake by mutableStateOf(false)

    private var trustedCertificatesState by mutableStateOf("")

    /** Certificates trusted for their own servers, as `host=fingerprint` lines; every API client uses them. */
    var trustedCertificates: String
        get() = trustedCertificatesState
        set(value) {
            trustedCertificatesState = value
            TrustedCertificates.restore(value)
        }

    /** Whether Hide budget amounts also masks account, category and payee names, for sharing the screen. */
    var privacyMaskNames by mutableStateOf(false)

    /** The tab the app opens on, by route name; Home when blank or not shown. */
    var startPageName by mutableStateOf("")

    /** The account new transactions start in, ahead of the last one used; none when blank. */
    var defaultTransactionAccountId by mutableStateOf("")

    /** Whether saving a transaction shows what's left in its category and the account's balance. */
    var balanceAfterSaveEnabled by mutableStateOf(true)

    /** Whether a category picked for a new transaction stays when the budget's rules would set another. */
    var keepCategoryOverRules by mutableStateOf(true)
    var exchangeRateFetching by mutableStateOf(ExchangeRateFetching())

    var watchSettings by mutableStateOf(WatchSettings())

    /** Whether automation apps such as Tasker may add transactions, and separately read budget numbers. */
    var automationWritesEnabled by mutableStateOf(false)
    var automationReadsEnabled by mutableStateOf(false)

    /** Whether transactions automation apps add wait under To approve on their account until the user approves them. */
    var automationReviewFirst by mutableStateOf(false)

    /** Wallet cards linked to accounts for the tap-to-pay automation, as [WalletCards] stores them. */
    var walletCardAccounts by mutableStateOf("")

    /** Whether payment notifications from the apps in [notificationCaptureApps] are read and held under To approve. */
    var notificationCaptureEnabled by mutableStateOf(false)
    var notificationCaptureApps by mutableStateOf("")

    /** The budgets the app last listed, so Shortcuts can offer them; see [AutomationBudgets]. */
    var automationBudgets by mutableStateOf("")
    var collapsedBudgetSections by mutableStateOf("")
    var pinnedCategoryIds by mutableStateOf("")
    var menuPins by mutableStateOf(MENU_PINS_UNSET)
    var categoryIconOverrides by mutableStateOf("")

    /** Each saved category's automatic icon, distinct within its group; see [automaticCategoryIcons]. */
    var automaticCategoryIcons by mutableStateOf<Map<String, ImageVector>>(emptyMap())

    /** The user's own "Lock editing" setting. */
    var lockEditing by mutableStateOf(false)

    /** Set while Tandem no longer supports the server's Actual release; it lifts once the server is updated. */
    var actualUnsupported by mutableStateOf(false)

    /** Editing is locked, by the user or by an Actual server Tandem no longer supports. */
    val readOnlyMode get() = lockEditing || actualUnsupported
    var hasDismissedBudgetHint by mutableStateOf(false)
    var biometricLockEnabled by mutableStateOf(false)
    var appLockDelay by mutableStateOf(AppLockDelay.ONE_MINUTE)
    var rememberBudgetPasswordWithBiometrics by mutableStateOf(false)
    var reduceMotionOverride by mutableStateOf<Boolean?>(null)
    var systemReduceMotionEnabled by mutableStateOf(false)
    val reduceMotion: Boolean get() = reduceMotionOverride ?: systemReduceMotionEnabled
    var appLanguage by mutableStateOf("")
    var budgetScrollToSummaryRequested by mutableStateOf(false)

    /** Set once the permissions step has been shown, so it shows only once per install. */
    var permissionsReviewed by mutableStateOf(false)

    /** The permissions step was opened at launch for an install that never saw it, so it returns to the app. */
    var permissionsFromStartup by mutableStateOf(false)
    var interfaceMode by mutableStateOf(InterfaceMode.MINIMAL)
    var modeSwitchTarget by mutableStateOf<InterfaceMode?>(null)

    /** Starts a switch; the app applies it once the splash covers the screen. */
    fun switchInterfaceMode(mode: InterfaceMode) {
        if (mode != interfaceMode && modeSwitchTarget == null) modeSwitchTarget = mode
    }

    var experienceSettingsJson by mutableStateOf(EMPTY_JSON_OBJECT)
    var backupLogJson by mutableStateOf(EMPTY_JSON_OBJECT)

    /** Personalization for the open budget; null until the person has decided, so setup can ask once. */
    val experience: ExperienceSettings? get() = decodeExperienceSettings(experienceSettingsJson)[selectedBudgetId]

    fun updateExperience(change: (ExperienceSettings) -> ExperienceSettings) {
        val all = decodeExperienceSettings(experienceSettingsJson)
        experienceSettingsJson = encodeExperienceSettings(all + (selectedBudgetId to change(all[selectedBudgetId] ?: ExperienceSettings())))
    }

    /** Gives a budget opened after setup the personalization already chosen, so it isn't asked again per budget. */
    fun inheritExperience() {
        val all = decodeExperienceSettings(experienceSettingsJson)
        if (selectedBudgetId in all) return
        val chosen = all.values.lastOrNull() ?: return
        experienceSettingsJson = encodeExperienceSettings(all + (selectedBudgetId to chosen))
    }

    fun resetExperience() {
        experienceSettingsJson = encodeExperienceSettings(decodeExperienceSettings(experienceSettingsJson) - selectedBudgetId)
    }

    var pendingSetupAfterUnlock by mutableStateOf(false)
    var unlockFailureCount by mutableStateOf(0)
    var localServerUrl by mutableStateOf("")
    var unlockRetryAtEpochMillis by mutableStateOf(0L)
    var settingsStorageError by mutableStateOf<String?>(null)
    var settingsStorageRetry by mutableStateOf(0)
    var settingsStorageReady by mutableStateOf(false)
    val scrollPositions = mutableMapOf<String, Int>()
    val lazyScrollPositions = mutableMapOf<String, Pair<Int, Int>>()

    /** A statement shared, dropped or picked before its account: it replaces any account choice still waiting. */
    fun offerStatementFile(file: PickedStatementFile) {
        pendingStatementFile = file
        choosingStatementAccount = false
        statementPickAccountId = null
    }

    fun clearBudgetSession() {
        selectedBudget = ""
        choosingStatementAccount = false
        statementPickAccountId = null
        selectedBudgetId = ""
        selectedBudgetEncrypted = false
        cachedBudgetCatalogJson = ""
        budgetDisplaySettings = null
        reportsBudgetId = ""
        reportsMonthId = currentMonthId()
        selectedReportKindName = ReportKind.SPENDING_BY_CATEGORY.name
        budgetTemplatesJson = ""
        selectedAccountId = ""
        selectedCategoryGroupId = ""
        selectedCategoryId = ""
        selectedMonth = currentMonthLabel()
        selectedMonthId = currentMonthId()
        pendingScheduleToOpenId = null
        pendingScheduleEditId = null
        pendingScheduleSeed = null
        categoryEditRequested = false
        categoryMoveMoneyRequest = null
        budgetSheetRequest = null
        clearTransactionSession()
        collapsedBudgetSections = ""
        pinnedCategoryIds = ""
        categoryIconOverrides = ""
        activitySearchQuery = ""
        activitySearchFilters = emptyList()
        rulesReferenceFilter = null
        activitySearchCache = null
        activitySearchResultCache = null
        scrollPositions.clear()
        lazyScrollPositions.clear()
    }

    fun persistentSettings(): Map<String, String> =
        mapOf(
            THEME_KEY to theme.name,
            ACCENT_KEY to accent.name,
            "backgroundStyle" to backgroundStyle,
            "workspace" to workspace.encode(),
            "listPaneFraction" to listPaneFraction?.toString().orEmpty(),
            "homeLayout" to homeLayout,
            BUDGET_CATEGORY_STYLE_KEY to budgetCategoryStyle.name,
            MONTH_START_DAY_KEY to monthStartDay.toString(),
            MONTH_START_PREVIOUS_WORKING_DAY_KEY to monthStartPreviousWorkingDay.toString(),
            "budgetHideSpentCategories" to budgetHideSpentCategories.toString(),
            "budgetStatusColors" to budgetStatusColors.toString(),
            "budgetGroupTotals" to budgetGroupTotals.toString(),
            PRIVACY_MODE_ENABLED_KEY to privacyModeEnabled.toString(),
            "bankIconsEnabled" to bankIconsEnabled.toString(),
            "investmentPricesEnabled" to investmentPricesEnabled.toString(),
            "cryptoPricesEnabled" to cryptoPricesEnabled.toString(),
            "hideAmountsGesture" to hideAmountsGesture.toString(),
            "hideAmountsShake" to hideAmountsShake.toString(),
            TrustedCertificates.PREFERENCE_KEY to trustedCertificates,
            "privacyMaskNames" to privacyMaskNames.toString(),
            "startPage" to startPageName,
            "defaultTransactionAccountId" to defaultTransactionAccountId,
            "balanceAfterSaveEnabled" to balanceAfterSaveEnabled.toString(),
            "keepCategoryOverRules" to keepCategoryOverRules.toString(),
            AutomationAccess.WRITES to automationWritesEnabled.toString(),
            AutomationAccess.READS to automationReadsEnabled.toString(),
            AutomationAccess.REVIEW to automationReviewFirst.toString(),
            WalletCards.PREFERENCE to walletCardAccounts,
            NotificationCapture.ENABLED to notificationCaptureEnabled.toString(),
            NotificationCapture.APPS to notificationCaptureApps,
            AutomationBudgets.PREFERENCE to automationBudgets,
            "collapsedBudgetSections" to collapsedBudgetSections,
            PINNED_CATEGORY_IDS_KEY to pinnedCategoryIds,
            "menuPins" to menuPins,
            "categoryIconOverrides" to categoryIconOverrides,
            READ_ONLY_MODE_KEY to lockEditing.toString(),
            ACTUAL_UNSUPPORTED_KEY to actualUnsupported.toString(),
            "hasDismissedBudgetHint" to hasDismissedBudgetHint.toString(),
            BIOMETRIC_LOCK_ENABLED_KEY to biometricLockEnabled.toString(),
            "appLockDelay" to appLockDelay.name,
        ) + budgetSessionSettings() + accountPhotos.mapKeys { ACCOUNT_PHOTO_PREFIX + it.key } + syncPreferences() +
            exchangeRateFetching.toPreferences() + watchSettings.toPreferences() +
            mapOf(
                "permissionsReviewed" to permissionsReviewed.toString(),
                "interfaceMode" to interfaceMode.name,
                "experienceSettingsJson" to experienceSettingsJson,
                "backupLogJson" to backupLogJson,
                "unlockFailureCount" to unlockFailureCount.toString(),
                "localServerUrl" to localServerUrl,
                LAST_TRANSACTION_ACCOUNT_ID_KEY to lastTransactionAccountId,
                "recentServerUrls" to recentServerUrls,
                "unlockRetryAtEpochMillis" to unlockRetryAtEpochMillis.toString(),
            ) + notificationPreferences()

    private fun restoreConnections(saved: Map<String, String>) {
        bankIconsEnabled = saved.restoredBoolean("bankIconsEnabled", bankIconsEnabled)
        investmentPricesEnabled = saved.restoredBoolean("investmentPricesEnabled", investmentPricesEnabled)
        cryptoPricesEnabled = saved.restoredBoolean("cryptoPricesEnabled", cryptoPricesEnabled)
        exchangeRateFetching = ExchangeRateFetching.from(saved)
    }

    private fun restoreEditingLock(saved: Map<String, String>) {
        lockEditing = saved.restoredBoolean(READ_ONLY_MODE_KEY, lockEditing)
        actualUnsupported = saved.restoredBoolean(ACTUAL_UNSUPPORTED_KEY, actualUnsupported)
    }

    fun restorePersistentSettings(saved: Map<String, String>) {
        theme = ThemeMode.entries.firstOrNull { it.name == saved[THEME_KEY] } ?: theme
        accent = AccentChoice.entries.firstOrNull { it.name == saved[ACCENT_KEY] } ?: accent
        backgroundStyle = saved.restoredString("backgroundStyle", backgroundStyle)
        workspace = saved["workspace"]?.let(Workspace::decode) ?: workspace
        listPaneFraction = saved["listPaneFraction"]?.toFloatOrNull()?.takeIf { it > 0f && it < 1f } ?: listPaneFraction
        homeLayout = saved.restoredString("homeLayout", homeLayout)
        budgetCategoryStyle = budgetCategoryStyleNamed(saved[BUDGET_CATEGORY_STYLE_KEY], budgetCategoryStyle)
        monthStartDay = saved[MONTH_START_DAY_KEY]?.toIntOrNull()?.coerceIn(1, MonthStart.MAX_DAY) ?: monthStartDay
        monthStartPreviousWorkingDay = saved.restoredBoolean(MONTH_START_PREVIOUS_WORKING_DAY_KEY, monthStartPreviousWorkingDay)
        budgetHideSpentCategories = saved.restoredBoolean("budgetHideSpentCategories", budgetHideSpentCategories)
        budgetStatusColors = saved.restoredBoolean("budgetStatusColors", budgetStatusColors)
        budgetGroupTotals = saved.restoredBoolean("budgetGroupTotals", budgetGroupTotals)
        privacyModeEnabled = saved.restoredBoolean(PRIVACY_MODE_ENABLED_KEY, privacyModeEnabled)
        restoreConnections(saved)
        hideAmountsGesture = saved.restoredBoolean("hideAmountsGesture", hideAmountsGesture)
        hideAmountsShake = saved.restoredBoolean("hideAmountsShake", hideAmountsShake)
        trustedCertificates = saved.restoredString(TrustedCertificates.PREFERENCE_KEY, trustedCertificates)
        privacyMaskNames = saved.restoredBoolean("privacyMaskNames", privacyMaskNames)
        startPageName = saved.restoredString("startPage", startPageName)
        defaultTransactionAccountId = saved.restoredString("defaultTransactionAccountId", defaultTransactionAccountId)
        balanceAfterSaveEnabled = saved.restoredBoolean("balanceAfterSaveEnabled", balanceAfterSaveEnabled)
        keepCategoryOverRules = saved.restoredBoolean("keepCategoryOverRules", keepCategoryOverRules)
        restoreAutomationSettings(saved)
        watchSettings = WatchSettings.from(saved)
        collapsedBudgetSections = saved.restoredString("collapsedBudgetSections", collapsedBudgetSections)
        pinnedCategoryIds = saved.restoredString(PINNED_CATEGORY_IDS_KEY, pinnedCategoryIds)
        menuPins = saved.restoredString("menuPins", menuPins)
        categoryIconOverrides = saved.restoredString("categoryIconOverrides", categoryIconOverrides)
        restoreEditingLock(saved)
        hasDismissedBudgetHint = saved.restoredBoolean("hasDismissedBudgetHint", hasDismissedBudgetHint)
        biometricLockEnabled = saved.restoredBoolean(BIOMETRIC_LOCK_ENABLED_KEY, biometricLockEnabled)
        appLockDelay = AppLockDelay.restore(saved["appLockDelay"]) ?: appLockDelay
        restoreBudgetSession(saved)
        reduceMotionOverride =
            when (saved[REDUCE_MOTION_MODE_KEY]) {
                REDUCE_MOTION_ON -> true
                REDUCE_MOTION_OFF -> false
                "system" -> null
                else -> reduceMotionOverride
            }
        appLanguage = saved.restoredString("appLanguage", appLanguage)
        restoreSyncSettings(saved)
        permissionsReviewed = saved.restoredBoolean("permissionsReviewed", permissionsReviewed)
        interfaceMode = InterfaceMode.entries.firstOrNull { it.name == saved["interfaceMode"] } ?: interfaceMode
        experienceSettingsJson = saved.restoredString("experienceSettingsJson", experienceSettingsJson)
        backupLogJson = saved.restoredString("backupLogJson", backupLogJson)
        restoreDeviceHistory(saved)
        restoreNotificationSettings(saved)
        accountPhotos =
            saved
                .filterKeys { it.startsWith(ACCOUNT_PHOTO_PREFIX) }
                .mapKeys { it.key.removePrefix(ACCOUNT_PHOTO_PREFIX) }
                .takeIf { it.isNotEmpty() } ?: accountPhotos
    }

    private fun restoreAutomationSettings(saved: Map<String, String>) {
        automationWritesEnabled = saved.restoredBoolean(AutomationAccess.WRITES, automationWritesEnabled)
        automationReadsEnabled = saved.restoredBoolean(AutomationAccess.READS, automationReadsEnabled)
        automationReviewFirst = saved.restoredBoolean(AutomationAccess.REVIEW, automationReviewFirst)
        walletCardAccounts = saved.restoredString(WalletCards.PREFERENCE, walletCardAccounts)
        notificationCaptureEnabled = saved.restoredBoolean(NotificationCapture.ENABLED, notificationCaptureEnabled)
        notificationCaptureApps = saved.restoredString(NotificationCapture.APPS, notificationCaptureApps)
        automationBudgets = saved.restoredString(AutomationBudgets.PREFERENCE, automationBudgets)
    }

    /** The phone notification choices as background sync reads them. */
    val notificationPolicy: NotificationPolicy get() = NotificationPolicy.read(persistentSettings())

    companion object {
        val Saver =
            mapSaver<AppState>(
                save = { state ->
                    // Actual and budget passwords must stay out of saved instance state.
                    mapOf(
                        THEME_KEY to state.theme.name,
                        ACCENT_KEY to state.accent.name,
                        SELECTED_BUDGET_KEY to state.selectedBudget,
                        SELECTED_BUDGET_ID_KEY to state.selectedBudgetId,
                        SELECTED_BUDGET_ENCRYPTED_KEY to state.selectedBudgetEncrypted,
                        "cachedBudgetCatalogJson" to state.cachedBudgetCatalogJson,
                        "selectedMonth" to state.selectedMonth,
                        "selectedMonthId" to state.selectedMonthId,
                        "reportsMonthId" to state.reportsMonthId,
                        "selectedReportKindName" to state.selectedReportKindName,
                        "reportsBudgetId" to state.reportsBudgetId,
                        "reportsPeriodMode" to state.reportsPeriodMode,
                        "reportsRangeMonths" to state.reportsRangeMonths,
                        "reportsRangePreset" to state.reportsRangePreset,
                        "reportsNetWorthRange" to state.reportsNetWorthRange,
                        "statementCsvMappingsJson" to state.statementCsvMappingsJson,
                        "selectedAccountId" to state.selectedAccountId,
                        "selectedCategoryGroupId" to state.selectedCategoryGroupId,
                        "selectedCategoryId" to state.selectedCategoryId,
                        "pendingScheduleToOpenId" to state.pendingScheduleToOpenId,
                        "selectedTransactionRecordId" to state.selectedTransactionRecordId,
                        "selectedTransactionAccountId" to state.selectedTransactionAccountId,
                        "selectedTransactionPayeeId" to state.selectedTransactionPayeeId,
                        "selectedTransactionCategoryId" to state.selectedTransactionCategoryId,
                        "selectedTransactionDate" to state.selectedTransactionDate,
                        "selectedTransactionAccountName" to state.selectedTransactionAccountName,
                        "selectedTransactionPayeeName" to state.selectedTransactionPayeeName,
                        "selectedTransactionCategoryName" to state.selectedTransactionCategoryName,
                        "selectedTransactionNotes" to state.selectedTransactionNotes,
                        "selectedTransactionIsTransfer" to state.selectedTransactionIsTransfer,
                        "selectedConflictOperationId" to state.selectedConflictOperationId,
                        SERVER_URL_KEY to state.serverUrl,
                        "transactionAmount" to state.transactionAmount,
                        "transactionAccount" to state.transactionAccount,
                        "newTransactionAccountId" to state.newTransactionAccountId,
                        "newTransactionInitialAccountId" to state.newTransactionInitialAccountId,
                        "newTransactionInitialAccountName" to state.newTransactionInitialAccountName,
                        "transactionPayee" to state.transactionPayee,
                        "newTransactionPayeeId" to state.newTransactionPayeeId,
                        "transactionCategory" to state.transactionCategory,
                        "newTransactionCategoryId" to state.newTransactionCategoryId,
                        "transactionDate" to state.transactionDate,
                        "newTransactionInitialDate" to state.newTransactionInitialDate,
                        "transactionType" to state.transactionType,
                        "transactionNotes" to state.transactionNotes,
                        "transactionSplit" to state.transactionSplit?.encode(),
                        "selectedTransactionSplit" to state.selectedTransactionSplit?.encode(),
                        "selectedTransactionAmountMinor" to state.selectedTransactionAmountMinor,
                        "selectedTransactionIsLive" to state.selectedTransactionIsLive,
                        "conflictChoice" to state.conflictChoice,
                        "backgroundStyle" to state.backgroundStyle,
                        "workspace" to state.workspace.encode(),
                        "homeLayout" to state.homeLayout,
                        BUDGET_CATEGORY_STYLE_KEY to state.budgetCategoryStyle.name,
                        PRIVACY_MODE_ENABLED_KEY to state.privacyModeEnabled,
                        "collapsedBudgetSections" to state.collapsedBudgetSections,
                        PINNED_CATEGORY_IDS_KEY to state.pinnedCategoryIds,
                        "categoryIconOverrides" to state.categoryIconOverrides,
                        READ_ONLY_MODE_KEY to state.lockEditing,
                        ACTUAL_UNSUPPORTED_KEY to state.actualUnsupported,
                        "hasDismissedBudgetHint" to state.hasDismissedBudgetHint,
                        BIOMETRIC_LOCK_ENABLED_KEY to state.biometricLockEnabled,
                        REDUCE_MOTION_OVERRIDE_KEY to state.reduceMotionOverride,
                        SYNC_ON_OPEN_KEY to state.syncOnOpen,
                        "appLanguage" to state.appLanguage,
                        BACKGROUND_SYNC_ENABLED_KEY to state.backgroundSyncEnabled,
                        ENCRYPTED_WIDGET_AMOUNTS_KEY to state.encryptedWidgetAmounts,
                        SYNC_NETWORK_KEY to state.syncNetwork.name,
                        HAS_COMPLETED_SYNC_ONBOARDING_KEY to state.hasCompletedSyncOnboarding,
                        SYNC_REMINDERS_KEY to state.syncReminders,
                        CONFLICT_REVIEW_ALERTS_KEY to state.conflictReviewAlerts,
                        REJECTED_EDIT_ALERTS_KEY to state.rejectedEditAlerts,
                        "scrollPositions" to state.scrollPositions.entries.joinToString("|") { "${it.key}:${it.value}" },
                        "lazyScrollPositions" to
                            state.lazyScrollPositions.entries.joinToString("|") { "${it.key}:${it.value.first},${it.value.second}" },
                    )
                },
                restore = { saved ->
                    AppState().apply {
                        theme = ThemeMode.entries.firstOrNull { it.name == saved[THEME_KEY] } ?: theme
                        accent = AccentChoice.entries.firstOrNull { it.name == saved[ACCENT_KEY] } ?: accent
                        selectedBudget = saved[SELECTED_BUDGET_KEY] as? String ?: selectedBudget
                        selectedBudgetId = saved[SELECTED_BUDGET_ID_KEY] as? String ?: selectedBudgetId
                        selectedBudgetEncrypted = saved[SELECTED_BUDGET_ENCRYPTED_KEY] as? Boolean ?: selectedBudgetEncrypted
                        cachedBudgetCatalogJson = saved["cachedBudgetCatalogJson"] as? String ?: cachedBudgetCatalogJson
                        selectedMonth = saved["selectedMonth"] as? String ?: selectedMonth
                        selectedMonthId = saved["selectedMonthId"] as? String ?: selectedMonthId
                        reportsMonthId = saved["reportsMonthId"] as? String ?: reportsMonthId
                        selectedReportKindName = saved["selectedReportKindName"] as? String ?: selectedReportKindName
                        reportsBudgetId = saved["reportsBudgetId"] as? String ?: reportsBudgetId
                        reportsPeriodMode = saved["reportsPeriodMode"] as? String ?: reportsPeriodMode
                        reportsRangeMonths =
                            (saved["reportsRangeMonths"] as? Int)?.coerceIn(MIN_REPORT_RANGE_MONTHS, MAX_REPORT_RANGE_MONTHS)
                                ?: reportsRangeMonths
                        reportsRangePreset = saved["reportsRangePreset"] as? String ?: reportsRangePreset
                        reportsNetWorthRange = saved["reportsNetWorthRange"] as? String ?: reportsNetWorthRange
                        statementCsvMappingsJson = saved["statementCsvMappingsJson"] as? String ?: statementCsvMappingsJson
                        selectedAccountId = saved["selectedAccountId"] as? String ?: selectedAccountId
                        selectedCategoryGroupId = saved["selectedCategoryGroupId"] as? String ?: selectedCategoryGroupId
                        selectedCategoryId = saved["selectedCategoryId"] as? String ?: selectedCategoryId
                        pendingScheduleToOpenId = saved["pendingScheduleToOpenId"] as? String
                        selectedTransactionRecordId = saved["selectedTransactionRecordId"] as? String ?: selectedTransactionRecordId
                        selectedTransactionAccountId = saved["selectedTransactionAccountId"] as? String ?: selectedTransactionAccountId
                        selectedTransactionPayeeId = saved["selectedTransactionPayeeId"] as? String ?: selectedTransactionPayeeId
                        selectedTransactionCategoryId = saved["selectedTransactionCategoryId"] as? String ?: selectedTransactionCategoryId
                        selectedTransactionDate = saved["selectedTransactionDate"] as? String ?: selectedTransactionDate
                        selectedTransactionAccountName =
                            saved["selectedTransactionAccountName"] as? String ?: selectedTransactionAccountName
                        selectedTransactionPayeeName = saved["selectedTransactionPayeeName"] as? String ?: selectedTransactionPayeeName
                        selectedTransactionCategoryName =
                            saved["selectedTransactionCategoryName"] as? String ?: selectedTransactionCategoryName
                        selectedTransactionNotes = saved["selectedTransactionNotes"] as? String ?: selectedTransactionNotes
                        selectedTransactionIsTransfer = saved["selectedTransactionIsTransfer"] as? Boolean ?: selectedTransactionIsTransfer
                        selectedConflictOperationId = saved["selectedConflictOperationId"] as? String ?: selectedConflictOperationId
                        serverUrl =
                            (saved[SERVER_URL_KEY] as? String)
                                ?.takeUnless { it.trim().equals("https://budget.example.com", ignoreCase = true) }
                                ?: serverUrl
                        transactionAmount = saved["transactionAmount"] as? String ?: transactionAmount
                        transactionAccount = saved["transactionAccount"] as? String ?: transactionAccount
                        newTransactionAccountId = saved["newTransactionAccountId"] as? String ?: newTransactionAccountId
                        newTransactionInitialAccountId =
                            saved["newTransactionInitialAccountId"] as? String ?: newTransactionInitialAccountId
                        newTransactionInitialAccountName =
                            saved["newTransactionInitialAccountName"] as? String ?: newTransactionInitialAccountName
                        transactionPayee = saved["transactionPayee"] as? String ?: transactionPayee
                        newTransactionPayeeId = saved["newTransactionPayeeId"] as? String ?: newTransactionPayeeId
                        transactionCategory = saved["transactionCategory"] as? String ?: transactionCategory
                        newTransactionCategoryId = saved["newTransactionCategoryId"] as? String ?: newTransactionCategoryId
                        transactionDate = saved["transactionDate"] as? String ?: transactionDate
                        newTransactionInitialDate = saved["newTransactionInitialDate"] as? String ?: newTransactionInitialDate
                        transactionType = saved["transactionType"] as? String ?: transactionType
                        transactionNotes = saved["transactionNotes"] as? String ?: transactionNotes
                        transactionSplit = TransactionSplitDraft.decode(saved["transactionSplit"] as? String)
                        selectedTransactionSplit = TransactionSplitDraft.decode(saved["selectedTransactionSplit"] as? String)
                        selectedTransactionAmountMinor = saved["selectedTransactionAmountMinor"] as? Long
                        selectedTransactionIsLive = saved["selectedTransactionIsLive"] as? Boolean ?: selectedTransactionIsLive
                        conflictChoice = saved["conflictChoice"] as? String ?: conflictChoice
                        backgroundStyle = saved["backgroundStyle"] as? String ?: backgroundStyle
                        workspace = (saved["workspace"] as? String)?.let(Workspace::decode) ?: workspace
                        homeLayout = saved["homeLayout"] as? String ?: homeLayout
                        budgetCategoryStyle = budgetCategoryStyleNamed(saved[BUDGET_CATEGORY_STYLE_KEY], budgetCategoryStyle)
                        privacyModeEnabled = saved[PRIVACY_MODE_ENABLED_KEY] as? Boolean ?: privacyModeEnabled
                        collapsedBudgetSections = saved["collapsedBudgetSections"] as? String ?: collapsedBudgetSections
                        pinnedCategoryIds = saved[PINNED_CATEGORY_IDS_KEY] as? String ?: pinnedCategoryIds
                        categoryIconOverrides = saved["categoryIconOverrides"] as? String ?: categoryIconOverrides
                        lockEditing = saved[READ_ONLY_MODE_KEY] as? Boolean ?: lockEditing
                        actualUnsupported = saved[ACTUAL_UNSUPPORTED_KEY] as? Boolean ?: actualUnsupported
                        hasDismissedBudgetHint = saved["hasDismissedBudgetHint"] as? Boolean ?: hasDismissedBudgetHint
                        biometricLockEnabled = saved[BIOMETRIC_LOCK_ENABLED_KEY] as? Boolean ?: biometricLockEnabled
                        selectedBudgetId = saved[SELECTED_BUDGET_ID_KEY] as? String ?: selectedBudgetId
                        reduceMotionOverride = saved[REDUCE_MOTION_OVERRIDE_KEY] as? Boolean
                        syncOnOpen = saved[SYNC_ON_OPEN_KEY] as? Boolean ?: syncOnOpen
                        appLanguage = saved["appLanguage"] as? String ?: appLanguage
                        backgroundSyncEnabled = saved[BACKGROUND_SYNC_ENABLED_KEY] as? Boolean ?: backgroundSyncEnabled
                        encryptedWidgetAmounts = saved[ENCRYPTED_WIDGET_AMOUNTS_KEY] as? Boolean ?: encryptedWidgetAmounts
                        syncNetwork = SyncNetwork.restore(saved[SYNC_NETWORK_KEY] as? String) ?: syncNetwork
                        hasCompletedSyncOnboarding = saved[HAS_COMPLETED_SYNC_ONBOARDING_KEY] as? Boolean ?: hasCompletedSyncOnboarding
                        syncReminders = saved[SYNC_REMINDERS_KEY] as? Boolean ?: syncReminders
                        conflictReviewAlerts = saved[CONFLICT_REVIEW_ALERTS_KEY] as? Boolean ?: conflictReviewAlerts
                        rejectedEditAlerts = saved[REJECTED_EDIT_ALERTS_KEY] as? Boolean ?: rejectedEditAlerts
                        scrollPositions.putAll(decodeScrollPositions(saved["scrollPositions"] as? String))
                        lazyScrollPositions.putAll(decodeLazyScrollPositions(saved["lazyScrollPositions"] as? String))
                    }
                },
            )
    }
}

private const val REDUCE_MOTION_OFF = "off"
