package app.tandemforactual.ui.core.state

import app.tandemforactual.api.client.BudgetCatalogItem
import app.tandemforactual.ui.core.HIGH_CONTRAST_KEY
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.parseAmountMinorUnits
import app.tandemforactual.ui.core.session.NetworkKind
import app.tandemforactual.ui.core.session.SyncNetwork
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.ColorVisionMode
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppStateTest {
    @Test
    fun setupRoutesUseTheirOwnBackAndProgressHeader() {
        assertFalse(shouldRenderRouteHeader(AppRoute.FIRST_SYNC, hasStationaryTabShell = false))
        assertFalse(shouldRenderRouteHeader(AppRoute.FIRST_SYNC, hasStationaryTabShell = true))
        assertFalse(shouldRenderRouteHeader(AppRoute.BUDGET_CHOOSER, hasStationaryTabShell = false))
        assertFalse(shouldRenderRouteHeader(AppRoute.BUDGET_CHOOSER, hasStationaryTabShell = true))
        assertFalse(shouldRenderRouteHeader(AppRoute.BUDGET_UNLOCK, hasStationaryTabShell = true))
    }

    @Test
    fun aBudgetOpenedAfterSetupKeepsThePersonalizationAlreadyChosen() {
        val state = AppState().apply { selectedBudgetId = "first" }
        state.inheritExperience()
        assertNull(state.experience)
        state.updateExperience { it.withGoals(setOf(FinancialGoal.DEBT)) }
        state.selectedBudgetId = "second"
        state.inheritExperience()
        assertEquals(setOf(FinancialGoal.DEBT), state.experience?.selectedGoals)
        state.updateExperience { it.withGoals(setOf(FinancialGoal.SAVINGS)) }
        state.inheritExperience()
        assertEquals(setOf(FinancialGoal.SAVINGS), state.experience?.selectedGoals)
    }

    @Test
    fun personalizationDoesNotRepeatItsTitleInTheRouteHeader() {
        assertFalse(shouldRenderRouteHeader(AppRoute.PERSONALIZE, hasStationaryTabShell = true))
        assertFalse(shouldRenderStandaloneRouteHeader(AppRoute.PERSONALIZE))
        assertFalse(shouldRenderStandaloneRouteHeader(AppRoute.BUDGET_CHOOSER))
        assertFalse(shouldRenderStandaloneRouteHeader(AppRoute.SETUP_COMPLETE))
    }

    @Test
    fun firstSyncUsesItsOwnProgressHeader() {
        assertFalse(shouldRenderRouteHeader(AppRoute.FIRST_SYNC, hasStationaryTabShell = false))
        assertFalse(shouldRenderStandaloneRouteHeader(AppRoute.FIRST_SYNC))
    }

    @Test
    fun backRequestsWaitForOpeningTransitionsAndQueueBehindBackAnimations() {
        assertEquals(
            BackRequestDisposition.DEFER_UNTIL_ROUTE_TRANSITION_FINISHES,
            backRequestDisposition(routeTransitionInputBlocked = true, backButtonTransitionRunning = false),
        )
        assertEquals(
            BackRequestDisposition.QUEUE_AFTER_BACK_TRANSITION,
            backRequestDisposition(routeTransitionInputBlocked = true, backButtonTransitionRunning = true),
        )
        assertEquals(
            BackRequestDisposition.START,
            backRequestDisposition(routeTransitionInputBlocked = false, backButtonTransitionRunning = false),
        )
    }

    @Test
    fun newInstallFollowsTheSystemAppearanceByDefault() {
        assertEquals(ThemeMode.SYSTEM, AppState().theme)
    }

    @Test
    fun pinnedCategoriesAndCollapsedBudgetSectionsSurviveAppRestart() {
        val state =
            AppState().apply {
                collapsedBudgetSections = "live:budget-a:pinned"
                pinnedCategoryIds = "budget-a:category-a"
            }
        val restored = AppState().apply { restorePersistentSettings(state.persistentSettings()) }

        assertEquals(state.collapsedBudgetSections, restored.collapsedBudgetSections)
        assertEquals(state.pinnedCategoryIds, restored.pinnedCategoryIds)
    }

    @Test
    fun mainCloudIndicatorDistinguishesOffSyncedSyncingAndAttentionStates() {
        fun status(
            syncEnabled: Boolean = true,
            isSyncing: Boolean = false,
            hasSyncError: Boolean = false,
            persistedSyncStatus: String? = "READY",
            pendingWriteStatuses: Collection<String> = emptyList(),
            hasSuccessfulSync: Boolean = true,
        ) = resolveMainCloudStatus(
            syncEnabled = syncEnabled,
            isSyncing = isSyncing,
            hasSyncError = hasSyncError,
            persistedSyncStatus = persistedSyncStatus,
            pendingWriteStatuses = pendingWriteStatuses,
            hasSuccessfulSync = hasSuccessfulSync,
        )

        assertEquals(MainCloudStatus.OFF, status(syncEnabled = false, hasSyncError = true))
        assertEquals(MainCloudStatus.SYNCED, status())
        assertEquals(MainCloudStatus.SYNCING, status(isSyncing = true, hasSyncError = true))
        assertEquals(MainCloudStatus.WAITING, status(pendingWriteStatuses = listOf("queued")))
        assertEquals(MainCloudStatus.WAITING, status(pendingWriteStatuses = listOf("sending")))
        assertEquals(MainCloudStatus.SYNCING, status(isSyncing = true, pendingWriteStatuses = listOf("queued")))
        assertEquals(MainCloudStatus.ERROR, status(hasSyncError = true))
        assertEquals(MainCloudStatus.ERROR, status(persistedSyncStatus = "FAILED"))
        assertEquals(MainCloudStatus.ERROR, status(pendingWriteStatuses = listOf("conflict")))
        assertEquals(MainCloudStatus.ERROR, status(persistedSyncStatus = "IDLE", hasSuccessfulSync = false))
        assertEquals(MainCloudStatus.OFFLINE, status().offlineWhen(deviceOffline = true))
        assertEquals(MainCloudStatus.SYNCED, status().offlineWhen(deviceOffline = false))
        assertEquals(MainCloudStatus.OFFLINE, status(pendingWriteStatuses = listOf("queued")).offlineWhen(deviceOffline = true))
        assertEquals(MainCloudStatus.ERROR, status(pendingWriteStatuses = listOf("conflict")).offlineWhen(deviceOffline = true))
        assertEquals(MainCloudStatus.OFF, status(syncEnabled = false).offlineWhen(deviceOffline = true))
        assertEquals(MainCloudStatus.SYNCING, status(isSyncing = true).offlineWhen(deviceOffline = true))
    }

    @Test
    fun newTransactionIsDirtyOnlyAfterUserChangesAFieldAndCanBeRestored() {
        val state =
            AppState().apply {
                transactionAmount = formatAmount(0)
                transactionAccount = "Checking"
                newTransactionAccountId = "checking-id"
                newTransactionInitialAccountName = transactionAccount
                newTransactionInitialAccountId = newTransactionAccountId
                transactionDate = "2026-11-08"
                newTransactionInitialDate = transactionDate
                transactionPayee = ""
                transactionCategory = ""
                transactionType = "Spending"
                transactionNotes = ""
            }

        assertFalse(transactionFormHasUnsavedChanges(state, AppRoute.NEW_TRANSACTION))
        state.transactionType = "Transfer"
        assertFalse(transactionFormHasUnsavedChanges(state, AppRoute.NEW_TRANSACTION))
        state.transactionReceiptPhoto = byteArrayOf(1)
        assertTrue(transactionFormHasUnsavedChanges(state, AppRoute.NEW_TRANSACTION))
        state.transactionPayee = "Corner Market"
        state.newTransactionPayeeId = "payee-id"
        state.transactionAmount = state.formatAmount(4_218)
        assertTrue(transactionFormHasUnsavedChanges(state, AppRoute.NEW_TRANSACTION))

        restoreTransactionFormBaseline(state, AppRoute.NEW_TRANSACTION)

        assertFalse(transactionFormHasUnsavedChanges(state, AppRoute.NEW_TRANSACTION))
        assertNull(state.transactionReceiptPhoto)
        assertEquals("", state.transactionPayee)
        assertEquals(0L, state.parseAmountMinorUnits(state.transactionAmount))
    }

    @Test
    fun anotherTransactionKeepsTheAccountAndDateAsItsNewStartingPoint() {
        val state =
            AppState().apply {
                newTransactionInitialAccountId = "checking-id"
                newTransactionInitialAccountName = "Checking"
                newTransactionInitialDate = "2026-11-08"
                newTransactionAccountId = "card-id"
                transactionAccount = "Card"
                transactionDate = "2026-11-06"
                transactionAmount = formatAmount(4_218)
                transactionPayee = "Corner Market"
                newTransactionPayeeId = "payee-id"
                transactionCategory = "Groceries"
                newTransactionCategoryId = "food-id"
                transactionType = "Income"
                transactionNotes = "Weekly shop"
            }

        startAnotherTransaction(state)

        assertFalse(transactionFormHasUnsavedChanges(state, AppRoute.NEW_TRANSACTION))
        assertEquals(1, state.transactionsAddedInARow)
        assertEquals("card-id", state.newTransactionAccountId)
        assertEquals("Card", state.transactionAccount)
        assertEquals("2026-11-06", state.transactionDate)
        assertEquals("", state.transactionPayee)
        assertEquals("", state.newTransactionCategoryId)
        assertEquals("Spending", state.transactionType)
        assertEquals("", state.transactionNotes)
        assertEquals(0L, state.parseAmountMinorUnits(state.transactionAmount))
    }

    @Test
    fun editTransactionDetectsChangesToEditableValuesAndRestoresItsBaseline() {
        val originalSplit =
            TransactionSplitDraft(
                listOf(
                    SplitLine(1, "20.00", "food-id", "Groceries"),
                    SplitLine(2, "22.18", "home-id", "Home"),
                ),
            )
        val state =
            AppState().apply {
                selectedTransactionAmountMinor = -4_218L
                selectedTransactionNotes = "Lunch"
                selectedTransactionAccountId = "checking-id"
                selectedTransactionPayeeId = "payee-id"
                selectedTransactionCategoryId = "food-id"
                selectedTransactionDate = "2026-11-01"
                selectedTransactionAccountName = "Checking"
                selectedTransactionPayeeName = "Corner Market"
                selectedTransactionCategoryName = "Groceries"
                transactionAmount = formatAmount(4_218)
                transactionNotes = "Lunch"
                newTransactionAccountId = "checking-id"
                newTransactionPayeeId = "payee-id"
                newTransactionCategoryId = "food-id"
                transactionDate = "2026-11-01"
                transactionAccount = "Checking"
                transactionPayee = "Corner Market"
                transactionCategory = "Groceries"
                selectedTransactionSplit = originalSplit
                transactionSplit = originalSplit
            }

        assertFalse(transactionFormHasUnsavedChanges(state, AppRoute.EDIT_TRANSACTION))
        state.transactionSplit = state.transactionSplit?.setAmount(1, "30.00")
        assertTrue(transactionFormHasUnsavedChanges(state, AppRoute.EDIT_TRANSACTION))
        state.transactionDate = "2026-11-02"
        state.transactionNotes = "Dinner"
        assertTrue(transactionFormHasUnsavedChanges(state, AppRoute.EDIT_TRANSACTION))

        restoreTransactionFormBaseline(state, AppRoute.EDIT_TRANSACTION)

        assertFalse(transactionFormHasUnsavedChanges(state, AppRoute.EDIT_TRANSACTION))
        assertEquals("2026-11-01", state.transactionDate)
        assertEquals("Lunch", state.transactionNotes)
        assertEquals(originalSplit, state.transactionSplit)
    }

    @Test
    fun startupOpensCachedBudgetWithoutWaitingForDeviceCredentialRestore() {
        assertEquals(
            AppStartupDestination.CACHED_BUDGET,
            resolveAppStartupDestination(
                cacheDiscoveryComplete = true,
                hasCachedBudget = true,
                preferencesReady = true,
                sessionRestoreComplete = false,
                isAuthenticated = false,
            ),
        )
        assertEquals(
            AppStartupDestination.WAIT,
            resolveAppStartupDestination(
                cacheDiscoveryComplete = true,
                hasCachedBudget = true,
                preferencesReady = false,
                sessionRestoreComplete = false,
                isAuthenticated = false,
            ),
        )
        assertEquals(
            AppStartupDestination.WAIT,
            resolveAppStartupDestination(
                cacheDiscoveryComplete = true,
                hasCachedBudget = false,
                preferencesReady = false,
                sessionRestoreComplete = true,
                isAuthenticated = false,
            ),
        )
        assertEquals(
            AppStartupDestination.WELCOME,
            resolveAppStartupDestination(
                cacheDiscoveryComplete = true,
                hasCachedBudget = false,
                preferencesReady = true,
                sessionRestoreComplete = true,
                isAuthenticated = false,
            ),
        )
        assertEquals(
            AppStartupDestination.BUDGET_CHOOSER,
            resolveAppStartupDestination(
                cacheDiscoveryComplete = true,
                hasCachedBudget = false,
                preferencesReady = true,
                sessionRestoreComplete = true,
                isAuthenticated = true,
            ),
        )
    }

    @Test
    fun startupNeverSendsASetUpDeviceBackIntoSetupWhileItsSettingsAreUnread() {
        assertEquals(
            AppStartupDestination.WAIT,
            resolveAppStartupDestination(
                cacheDiscoveryComplete = true,
                hasCachedBudget = false,
                preferencesReady = false,
                sessionRestoreComplete = true,
                isAuthenticated = true,
            ),
        )
        assertEquals(
            listOf(250L, 500L, 1_000L, 2_000L, 4_000L, 5_000L, 5_000L),
            (1..7).map(::settingsReadRetryDelayMillis),
        )
    }

    @Test
    fun highContrastDefaultsOffAndPersistsAcrossRecreation() {
        assertFalse(AppState().highContrast)
        assertFalse(AppState().apply { restorePersistentSettings(mapOf(HIGH_CONTRAST_KEY to "invalid")) }.highContrast)
        val original =
            AppState().apply {
                theme = ThemeMode.PURE_BLACK
                colorVision = ColorVisionMode.RED_GREEN
                highContrast = true
            }
        val restored = AppState().apply { restorePersistentSettings(original.persistentSettings()) }
        assertTrue(restored.highContrast)
        assertEquals(ThemeMode.PURE_BLACK, restored.theme)
        assertEquals(ColorVisionMode.RED_GREEN, restored.colorVision)
        restored.highContrast = false
        assertFalse(AppState().apply { restorePersistentSettings(restored.persistentSettings()) }.highContrast)
    }

    @Test
    fun persistentSettingsRoundTripAcrossStateRecreation() {
        val original =
            AppState().apply {
                theme = ThemeMode.PURE_BLACK
                accent = AccentChoice.VIOLET
                backgroundStyle = "Plain"
                homeLayout = "Compact"
                selectedBudget = "Household"
                selectedBudgetId = "household-budget-id"
                selectedBudgetEncrypted = true
                serverUrl = "https://budget.example.test"
                cachedBudgetCatalogJson = encodeCachedBudgetCatalog(listOf(BudgetCatalogItem("household-budget-id", "Household", true)))
                reduceMotionOverride = true
                syncOnOpen = false
                backgroundSyncEnabled = true
                encryptedWidgetAmounts = true
                syncNetwork = SyncNetwork.MOBILE_DATA
                hasCompletedSyncOnboarding = true
                syncReminders = false
                conflictReviewAlerts = true
                rejectedEditAlerts = false
            }

        val restored = AppState().apply { restorePersistentSettings(original.persistentSettings()) }

        assertEquals(ThemeMode.PURE_BLACK, restored.theme)
        assertEquals(AccentChoice.VIOLET, restored.accent)
        assertEquals("Plain", restored.backgroundStyle)
        assertEquals("Compact", restored.homeLayout)
        assertEquals("Household", restored.selectedBudget)
        assertEquals("household-budget-id", restored.selectedBudgetId)
        assertEquals(true, restored.selectedBudgetEncrypted)
        assertEquals("https://budget.example.test", restored.serverUrl)
        assertEquals(
            listOf(BudgetCatalogItem("household-budget-id", "Household", true)),
            decodeCachedBudgetCatalog(restored.cachedBudgetCatalogJson),
        )
        assertEquals(true, restored.reduceMotion)
        assertEquals(false, restored.syncOnOpen)
        assertEquals(true, restored.backgroundSyncEnabled)
        assertEquals(true, restored.encryptedWidgetAmounts)
        assertEquals(SyncNetwork.MOBILE_DATA, restored.syncNetwork)
        assertEquals(true, restored.hasCompletedSyncOnboarding)
        assertEquals(false, restored.syncReminders)
        assertEquals(true, restored.conflictReviewAlerts)
        assertEquals(false, restored.rejectedEditAlerts)
    }

    @Test
    fun keepingTheChosenCategoryOverRulesIsOnByDefaultAndPersists() {
        assertEquals(true, AppState().keepCategoryOverRules)
        val off = AppState().apply { keepCategoryOverRules = false }.persistentSettings()
        assertEquals(false, AppState().apply { restorePersistentSettings(off) }.keepCategoryOverRules)
        assertEquals(true, AppState().apply { restorePersistentSettings(emptyMap()) }.keepCategoryOverRules)
    }

    @Test
    fun theSyncNetworkChoicePersistsByName() {
        assertEquals(SyncNetwork.WIFI, AppState().apply { restorePersistentSettings(mapOf("syncNetwork" to "WIFI")) }.syncNetwork)
        assertEquals(SyncNetwork.ANY, AppState().apply { restorePersistentSettings(mapOf("syncOnWifi" to "true")) }.syncNetwork)
        assertEquals(SyncNetwork.ANY, SyncNetwork.restore("unknown") ?: SyncNetwork.ANY)
        assertEquals(true, SyncNetwork.WIFI.allows(NetworkKind.UNMETERED))
        assertEquals(false, SyncNetwork.WIFI.allows(NetworkKind.METERED))
        assertEquals(true, SyncNetwork.MOBILE_DATA.allows(NetworkKind.METERED))
        assertEquals(false, SyncNetwork.MOBILE_DATA.allows(NetworkKind.UNMETERED))
        assertEquals(true, SyncNetwork.WIFI.allows(null))
    }

    @Test
    fun cachedBudgetCatalogIgnoresInvalidEntries() {
        val cached =
            decodeCachedBudgetCatalog(
                """[{"budgetId":"home","name":"Home","isEncrypted":false},{"budgetId":"bad"},7]""",
            )

        assertEquals(listOf(BudgetCatalogItem("home", "Home", false)), cached)
        assertEquals(emptyList(), decodeCachedBudgetCatalog("not-json"))
    }

    @Test
    fun cachedBudgetCatalogOnlyIncludesBudgetsWithLocalSnapshots() {
        val saved =
            listOf(
                BudgetCatalogItem("cached", "Household", true),
                BudgetCatalogItem("remote-only", "Travel", false),
            )
        val local =
            listOf(BudgetCatalogItem("cached", "Saved budget · CAD", false), BudgetCatalogItem("offline-only", "Saved budget · USD", false))

        assertEquals(
            listOf(BudgetCatalogItem("cached", "Household", true), BudgetCatalogItem("offline-only", "Saved budget · USD", false)),
            cachedBudgetsWithLocalSnapshots(saved, local),
        )
    }

    @Test
    fun cancellingAnOfflineBudgetOpenRestoresThePreviouslyOpenBudget() {
        val state =
            AppState().apply {
                selectedBudget = "Household"
                selectedBudgetId = "household-id"
                selectedBudgetEncrypted = true
                encryptedPassword = "temporary password"
                pendingBudgetSelectionOrigin = BudgetSelectionSnapshot("travel-id", "Travel", false)
            }

        assertTrue(state.restorePendingBudgetSelectionOrigin())
        assertEquals("Travel", state.selectedBudget)
        assertEquals("travel-id", state.selectedBudgetId)
        assertFalse(state.selectedBudgetEncrypted)
        assertEquals("", state.encryptedPassword)
        assertEquals(null, state.pendingBudgetSelectionOrigin)
        assertFalse(state.restorePendingBudgetSelectionOrigin())
    }

    @Test
    fun serverChoicesKeepCachedBudgetsAvailableForLocalViewing() {
        val server = listOf(BudgetCatalogItem("remote", "Travel", false), BudgetCatalogItem("cached", "Household", true))
        val cached = listOf(BudgetCatalogItem("cached", "Household", true), BudgetCatalogItem("offline", "Saved budget · USD", false))

        assertEquals(
            listOf(server[0], server[1], cached[1]),
            budgetChoicesForSelection(server, cached, serverCatalogLoaded = true),
        )
        assertEquals(cached, budgetChoicesForSelection(server, cached, serverCatalogLoaded = false))
    }

    @Test
    fun automaticSyncRunsOnlyForEligibleVisibleBudgetsAndIsRateLimited() {
        fun eligible(
            lastSyncAt: Long? = null,
            now: Long = 100_000L,
        ) = shouldTriggerAutomaticSync(
            isBudgetVisible = true,
            isAuthenticated = true,
            syncOnOpen = true,
            budgetId = "budget-1",
            isSyncing = false,
            encryptedBudgetNeedsPassword = false,
            hasEncryptionPassword = false,
            lastAutomaticSyncAtEpochMillis = lastSyncAt,
            nowEpochMillis = now,
        )

        assertTrue(eligible())
        assertFalse(eligible(lastSyncAt = 75_000L))
        assertTrue(eligible(lastSyncAt = 69_999L))
        assertFalse(
            shouldTriggerAutomaticSync(
                isBudgetVisible = true,
                isAuthenticated = false,
                syncOnOpen = true,
                budgetId = "budget-1",
                isSyncing = false,
                encryptedBudgetNeedsPassword = false,
                hasEncryptionPassword = false,
                lastAutomaticSyncAtEpochMillis = null,
                nowEpochMillis = 100_000L,
            ),
        )
    }

    @Test
    fun returningToBudgetFromAnotherTabOrDetailDoesNotStartAnExtraSync() {
        assertTrue(shouldTriggerAutomaticSyncForRouteEntry(AppRoute.STARTUP, AppRoute.BUDGET))
        assertTrue(shouldTriggerAutomaticSyncForRouteEntry(AppRoute.BUDGET_CHOOSER, AppRoute.BUDGET))
        assertFalse(shouldTriggerAutomaticSyncForRouteEntry(AppRoute.CATEGORY_GROUP, AppRoute.BUDGET))
        assertFalse(shouldTriggerAutomaticSyncForRouteEntry(AppRoute.ACCOUNTS, AppRoute.BUDGET))
        assertFalse(shouldTriggerAutomaticSyncForRouteEntry(AppRoute.FIRST_SYNC, AppRoute.BUDGET))
    }

    @Test
    fun unknownPreferencesAreNotRestoredOrSaved() {
        val restored =
            AppState().apply {
                restorePersistentSettings(
                    mapOf(
                        "faceUnlock" to "true",
                        "confirmBeforeDelete" to "false",
                    ),
                )
            }

        assertFalse("faceUnlock" in restored.persistentSettings())
        assertFalse("confirmBeforeDelete" in restored.persistentSettings())
    }

    @Test
    fun onlyTheEditorWithChangesAsksBeforeBack() {
        val state = AppState()

        state.markUnsavedChanges(AppRoute.RETIREMENT_MATCH, hasChanges = true)

        assertTrue(routeHasUnsavedChanges(state, AppRoute.RETIREMENT_MATCH))
        assertFalse(routeHasUnsavedChanges(state, AppRoute.RETIREMENT))
        assertFalse(routeHasUnsavedChanges(state, null))

        state.markUnsavedChanges(AppRoute.SHARED_BILL_EDIT, hasChanges = false)
        assertTrue(routeHasUnsavedChanges(state, AppRoute.RETIREMENT_MATCH))

        state.markUnsavedChanges(AppRoute.RETIREMENT_MATCH, hasChanges = false)
        assertFalse(routeHasUnsavedChanges(state, AppRoute.RETIREMENT_MATCH))
    }

    @Test
    fun widgetAmountsForEncryptedBudgetsAreOffByDefault() {
        val state = AppState()

        assertFalse(state.encryptedWidgetAmounts)
        assertEquals("false", state.persistentSettings()["encryptedWidgetAmounts"])
    }
}
