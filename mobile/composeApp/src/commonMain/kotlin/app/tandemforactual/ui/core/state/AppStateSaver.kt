package app.tandemforactual.ui.core.state

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.mapSaver
import app.tandemforactual.ui.core.ACTUAL_UNSUPPORTED_KEY
import app.tandemforactual.ui.core.BACKGROUND_SYNC_ENABLED_KEY
import app.tandemforactual.ui.core.BIOMETRIC_LOCK_ENABLED_KEY
import app.tandemforactual.ui.core.BUDGET_CATEGORY_STYLE_KEY
import app.tandemforactual.ui.core.CACHED_BUDGET_CATALOG_KEY
import app.tandemforactual.ui.core.CONFLICT_REVIEW_ALERTS_KEY
import app.tandemforactual.ui.core.CONNECTIONS_ASKED_KEY
import app.tandemforactual.ui.core.ENCRYPTED_WIDGET_AMOUNTS_KEY
import app.tandemforactual.ui.core.HAS_COMPLETED_SYNC_ONBOARDING_KEY
import app.tandemforactual.ui.core.PINNED_CATEGORY_IDS_KEY
import app.tandemforactual.ui.core.PRIVACY_MODE_ENABLED_KEY
import app.tandemforactual.ui.core.READ_ONLY_MODE_KEY
import app.tandemforactual.ui.core.REDUCE_MOTION_OVERRIDE_KEY
import app.tandemforactual.ui.core.REJECTED_EDIT_ALERTS_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_ENCRYPTED_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_ID_KEY
import app.tandemforactual.ui.core.SELECTED_BUDGET_KEY
import app.tandemforactual.ui.core.SERVER_URL_KEY
import app.tandemforactual.ui.core.SYNC_NETWORK_KEY
import app.tandemforactual.ui.core.SYNC_ON_OPEN_KEY
import app.tandemforactual.ui.core.SYNC_REMINDERS_KEY
import app.tandemforactual.ui.core.session.SyncNetwork

private const val FORM_SNAPSHOTS_KEY = "formSnapshots"
private const val SUBMISSIONS_KEY = "submittedForms"

/** Keeps the app's state across a restart by the system; passwords stay out of it. */
internal val appStateSaver: Saver<AppState, Any> =
    mapSaver<AppState>(
        save = { state ->
            // Actual and budget passwords must stay out of saved instance state.
            state.appearancePreferences() +
                mapOf(
                    SELECTED_BUDGET_KEY to state.selectedBudget,
                    SELECTED_BUDGET_ID_KEY to state.selectedBudgetId,
                    SELECTED_BUDGET_ENCRYPTED_KEY to state.selectedBudgetEncrypted,
                    CACHED_BUDGET_CATALOG_KEY to state.cachedBudgetCatalogJson,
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
                    "ruleEditorRuleId" to state.ruleEditorRuleId,
                    "customReportBudgetId" to state.selectedBudgetId,
                    "selectedCustomReportId" to state.selectedCustomReportId,
                    "selectedCustomReportName" to state.selectedCustomReportName,
                    "ruleEditorBudgetId" to state.selectedBudgetId,
                    FORM_SNAPSHOTS_KEY to state.formSnapshots.encode(),
                    SUBMISSIONS_KEY to state.submissions.encode(state.selectedBudgetId),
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
                    "newTransactionSubmissionId" to state.newTransactionSubmissionId,
                    "replacesOperationId" to state.replacesOperationId,
                    "replacedCategoryGone" to state.replacedCategoryGone,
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
                    PLANNING_INPUTS_KEY to encodePlanningInputs(state.planningInputsByBudget),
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
                    CONNECTIONS_ASKED_KEY to state.connectionsAsked,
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
                restoreAppearanceSettings(saved.mapValues { (_, v) -> v as? String ?: "" })
                selectedBudget = saved[SELECTED_BUDGET_KEY] as? String ?: selectedBudget
                budgetIdState = saved[SELECTED_BUDGET_ID_KEY] as? String ?: selectedBudgetId
                selectedBudgetEncrypted = saved[SELECTED_BUDGET_ENCRYPTED_KEY] as? Boolean ?: selectedBudgetEncrypted
                cachedBudgetCatalogJson = saved[CACHED_BUDGET_CATALOG_KEY] as? String ?: cachedBudgetCatalogJson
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
                if (saved["customReportBudgetId"] == selectedBudgetId) {
                    selectedCustomReportId = saved["selectedCustomReportId"] as? String ?: ""
                    selectedCustomReportName = saved["selectedCustomReportName"] as? String ?: ""
                }
                if (saved["ruleEditorBudgetId"] == selectedBudgetId) ruleEditorRuleId = saved["ruleEditorRuleId"] as? String
                formSnapshots.restore(saved[FORM_SNAPSHOTS_KEY], selectedBudgetId)
                submissions.restore(saved[SUBMISSIONS_KEY], selectedBudgetId)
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
                newTransactionSubmissionId = saved["newTransactionSubmissionId"] as? String ?: newTransactionSubmissionId
                newTransactionRestoredUnchecked = newTransactionSubmissionId.isNotBlank()
                replacesOperationId = saved["replacesOperationId"] as? String ?: replacesOperationId
                replacedCategoryGone = saved["replacedCategoryGone"] as? Boolean ?: replacedCategoryGone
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
                planningInputsByBudget = decodePlanningInputs(saved[PLANNING_INPUTS_KEY] as? String)
                budgetCategoryStyle = budgetCategoryStyleNamed(saved[BUDGET_CATEGORY_STYLE_KEY], budgetCategoryStyle)
                privacyModeEnabled = saved[PRIVACY_MODE_ENABLED_KEY] as? Boolean ?: privacyModeEnabled
                collapsedBudgetSections = saved["collapsedBudgetSections"] as? String ?: collapsedBudgetSections
                pinnedCategoryIds = saved[PINNED_CATEGORY_IDS_KEY] as? String ?: pinnedCategoryIds
                categoryIconOverrides = saved["categoryIconOverrides"] as? String ?: categoryIconOverrides
                lockEditing = saved[READ_ONLY_MODE_KEY] as? Boolean ?: lockEditing
                actualUnsupported = saved[ACTUAL_UNSUPPORTED_KEY] as? Boolean ?: actualUnsupported
                hasDismissedBudgetHint = saved["hasDismissedBudgetHint"] as? Boolean ?: hasDismissedBudgetHint
                biometricLockEnabled = saved[BIOMETRIC_LOCK_ENABLED_KEY] as? Boolean ?: biometricLockEnabled
                budgetIdState = saved[SELECTED_BUDGET_ID_KEY] as? String ?: selectedBudgetId
                reduceMotionOverride = saved[REDUCE_MOTION_OVERRIDE_KEY] as? Boolean
                syncOnOpen = saved[SYNC_ON_OPEN_KEY] as? Boolean ?: syncOnOpen
                appLanguage = saved["appLanguage"] as? String ?: appLanguage
                backgroundSyncEnabled = saved[BACKGROUND_SYNC_ENABLED_KEY] as? Boolean ?: backgroundSyncEnabled
                encryptedWidgetAmounts = saved[ENCRYPTED_WIDGET_AMOUNTS_KEY] as? Boolean ?: encryptedWidgetAmounts
                syncNetwork = SyncNetwork.restore(saved[SYNC_NETWORK_KEY] as? String) ?: syncNetwork
                hasCompletedSyncOnboarding = saved[HAS_COMPLETED_SYNC_ONBOARDING_KEY] as? Boolean ?: hasCompletedSyncOnboarding
                connectionsAsked = saved[CONNECTIONS_ASKED_KEY] as? Boolean ?: connectionsAsked
                syncReminders = saved[SYNC_REMINDERS_KEY] as? Boolean ?: syncReminders
                conflictReviewAlerts = saved[CONFLICT_REVIEW_ALERTS_KEY] as? Boolean ?: conflictReviewAlerts
                rejectedEditAlerts = saved[REJECTED_EDIT_ALERTS_KEY] as? Boolean ?: rejectedEditAlerts
                scrollPositions.putAll(decodeScrollPositions(saved["scrollPositions"] as? String))
                lazyScrollPositions.putAll(decodeLazyScrollPositions(saved["lazyScrollPositions"] as? String))
            }
        },
    )
