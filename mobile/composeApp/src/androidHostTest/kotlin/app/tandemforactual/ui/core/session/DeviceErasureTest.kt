package app.tandemforactual.ui.core.session

import app.tandemforactual.data.planning.PlanningFolder
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.store.WatchSettings
import app.tandemforactual.data.store.claimBudgets
import app.tandemforactual.data.store.findCachedBudgetIds
import app.tandemforactual.data.store.localBudgetIds
import app.tandemforactual.ui.core.VAULTS_WITH_UNSENT_EDITS_KEY
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.planning.ExchangeRateFetching
import app.tandemforactual.ui.core.session.planning.PlanningSyncAccess
import app.tandemforactual.ui.core.session.planning.PlanningSyncBackend
import app.tandemforactual.ui.core.session.planning.planningExchangeLock
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.PlanningInputs
import app.tandemforactual.ui.core.state.ReportKind
import app.tandemforactual.ui.core.state.clearErasedBudgets
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_sign_in_erase_unfinished
import app.tandemforactual.ui.generated.resources.session_sign_out_erase_unfinished
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.rules.Timeout
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DeviceErasureTest {
    /** A test that hangs fails here, with where it's stuck, instead of holding up the whole run. */
    @get:Rule
    val limit: Timeout = Timeout.seconds(60)

    private class FakeErasure(
        var works: Boolean = true,
        private val copies: Set<String> = emptySet(),
    ) : DeviceErasure {
        override var pending = false
        override var leftoversChecked = false
        override var databaseEmpty = false
        var finished = 0

        override fun begin() {
            databaseEmpty = false
            pending = true
        }

        override fun cancel() {
            pending = false
        }

        override fun databaseEmptied() {
            databaseEmpty = true
        }

        override fun finish(): Boolean {
            if (works) {
                pending = false
                finished += 1
            }
            return works
        }

        override fun copiedBudgetIds(): Set<String> = copies
    }

    private suspend fun signedInRig(
        erasure: DeviceErasure,
        copy: ChangedCopy = ChangedCopy(changes = 0),
        withPendingWrite: Boolean = false,
    ): PeopleRig {
        val rig = PeopleRig(budgetFiles = copy, erasure = erasure)
        assertTrue(rig.signIn(ANA))
        rig.saveBudget(ownerOf(ANA), withPendingWrite)
        return rig
    }

    @Test
    fun anEraseIsNotedBeforeItStartsAndForgottenOnceNothingIsLeft() =
        runBlocking {
            val erasure = FakeErasure()
            val copy = ChangedCopy(changes = 0)
            val rig = signedInRig(erasure, copy)
            rig.preferences.putValue("internal:seen", "budget-1")

            assertTrue(rig.session.signOutAndClearLocalData())
            assertTrue(erasure.pending, "the screens still have budget settings to forget")
            assertEquals(listOf("budget-1"), copy.removed)

            rig.session.finishErasing(mapOf("theme" to "dark"))

            assertFalse(erasure.pending)
            assertTrue(erasure.databaseEmpty)
            assertEquals(mapOf("theme" to "dark"), rig.preferences.read())
            assertNull(rig.session.signOutNotice)
        }

    @Test
    fun aRefusedEraseLeavesNoMark() =
        runBlocking {
            val erasure = FakeErasure()
            val rig = signedInRig(erasure, withPendingWrite = true)

            assertFalse(rig.session.signOutAndClearLocalData())

            assertFalse(erasure.pending)
            assertEquals(listOf("budget-1"), rig.repository.findCachedBudgetIds())
        }

    @Test
    fun nobodySignsInUntilAnUnfinishedEraseIsDone() =
        runBlocking {
            val erasure = FakeErasure(works = false)
            val rig = signedInRig(erasure)
            assertTrue(rig.session.signOutAndClearLocalData())
            rig.session.finishErasing(emptyMap())

            assertTrue(erasure.pending)
            assertEquals(uiText(Res.string.session_sign_out_erase_unfinished), rig.session.signOutNotice)
            assertFalse(rig.signIn(BEN))
            assertEquals(uiText(Res.string.session_sign_in_erase_unfinished), rig.session.signInError)

            erasure.works = true
            assertTrue(rig.signIn(BEN))
            assertFalse(erasure.pending)
        }

    @Test
    fun aDatabaseThatWasNeverEmptiedKeepsTheMarkUntilARestart() =
        runBlocking {
            val erasure = FakeErasure()
            val rig = signedInRig(erasure)
            assertTrue(rig.session.signOutAndClearLocalData())
            rig.database.close()
            rig.session.finishErasing(emptyMap())

            assertEquals(uiText(Res.string.session_sign_out_erase_unfinished), rig.session.signOutNotice)
            assertFalse(rig.session.finishPendingErase())
            assertFalse(rig.signIn(BEN))
            assertTrue(erasure.pending)
            assertFalse(erasure.databaseEmpty)
            assertEquals(0, erasure.finished)
        }

    @Test
    fun afterARestartTheMarkStaysWhileTheOldDatabaseMayStillBeThere() =
        runBlocking {
            val erasure = FakeErasure().apply { begin() }
            val rig = PeopleRig(erasure = erasure)

            assertFalse(rig.signIn(ANA))
            assertTrue(erasure.pending)

            erasure.databaseEmptied()
            assertTrue(rig.signIn(ANA))
            assertFalse(erasure.pending)
        }

    /** A planning folder that keeps its files, and lists them only once [answer] is given. */
    private class SlowFolder : PlanningFolder {
        val asked = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<Unit>()
        private val files = ConcurrentHashMap<String, ByteArray>()

        override suspend fun list(): List<String> {
            asked.complete(Unit)
            answer.await()
            return files.keys.toList()
        }

        override suspend fun read(name: String): ByteArray? = files[name]

        override suspend fun write(
            name: String,
            bytes: ByteArray,
        ) {
            files[name] = bytes
        }

        override suspend fun delete(name: String) {
            files.remove(name)
        }
    }

    @Test
    fun aPlanningSyncUnderWayAndOneWaitingWriteNothingBack() =
        runBlocking {
            val rig = signedInRig(FakeErasure())
            val planning = rig.session.planning
            PlanningStore(rig.database.planningRecordDao(), "budget-1", planning.keyring.cipherFor("budget-1")) { 1L }
                .put("goal-1", SavingsGoal.TYPE, JsonObject(emptyMap()))
            val folder = SlowFolder()
            planning.syncAccess = PlanningSyncAccess(PlanningSyncBackend.FOLDER, folder = "folder-1", openFolder = { folder })
            val running = async(Dispatchers.Default) { planning.sync("budget-1") }
            folder.asked.await()
            val waiting = async { planning.sync("budget-1") }
            yield()

            val erase = async { rig.session.finishErasing(mapOf("theme" to "dark")) }
            yield()
            folder.answer.complete(Unit)
            listOf(running, waiting, erase).awaitAll()

            assertEquals(emptyList(), rig.database.planningRecordDao().all("budget-1"))
            assertEquals(emptySet(), rig.repository.localBudgetIds())
            assertEquals(mapOf("theme" to "dark"), rig.preferences.read())
        }

    /** What an erase by an earlier version left in the settings. */
    private suspend fun PeopleRig.erasedBefore() = preferences.putValue(VAULTS_WITH_UNSENT_EDITS_KEY, "")

    @Test
    fun aRebuiltDatabaseNeverMakesCopiesInUseLookLeftBehind() =
        runBlocking {
            val copy = ChangedCopy()
            val erasure = FakeErasure(copies = setOf("budget-1"))
            val rig = PeopleRig(budgetFiles = copy, erasure = erasure)
            assertTrue(rig.signIn(ANA))

            rig.session.removeLeftoverCopies()
            assertTrue(erasure.leftoversChecked)
            rig.preferences.claimBudgets(ownerOf(ANA), listOf("budget-2"))
            rig.erasedBefore()
            rig.session.removeLeftoverCopies()

            assertEquals(emptyList(), copy.removed + copy.retired)
        }

    @Test
    fun copiesNoBudgetHereOwnsAreRemovedOnceAndOnesInUseStay() =
        runBlocking {
            val inUse = ChangedCopy(changes = 0)
            val known = signedInRig(FakeErasure(copies = setOf("budget-1")), inUse)
            known.erasedBefore()
            known.session.removeLeftoverCopies()
            assertEquals(emptyList(), inUse.removed)

            val stray = ChangedCopy(changes = 0)
            val rig = PeopleRig(budgetFiles = stray, erasure = FakeErasure(copies = setOf("budget-1")))
            rig.erasedBefore()
            rig.session.removeLeftoverCopies()
            rig.session.removeLeftoverCopies()
            assertEquals(listOf("budget-1"), stray.removed)
        }

    @Test
    fun aStrayCopyThatMayHoldChangesIsSetAsideInsteadOfDeleted() =
        runBlocking {
            for (copy in listOf(ChangedCopy(), ChangedCopy(readable = false))) {
                val rig = PeopleRig(budgetFiles = copy, erasure = FakeErasure(copies = setOf("budget-1")))
                rig.erasedBefore()

                rig.session.removeLeftoverCopies()

                assertEquals(emptyList(), copy.removed)
                assertEquals(listOf("budget-1"), copy.retired)
            }
        }

    @Test
    fun aFolderThatNeverAnswersDoesntHoldUpTheErase() =
        runBlocking {
            val rig = signedInRig(FakeErasure())
            val planning = rig.session.planning
            val folder = SlowFolder()
            planning.syncAccess = PlanningSyncAccess(PlanningSyncBackend.FOLDER, folder = "folder-1", openFolder = { folder })
            val running = async(Dispatchers.Default) { planning.sync("budget-1") }
            folder.asked.await()

            withTimeout(10_000) { rig.session.finishErasing(emptyMap()) }

            withTimeout(10_000) { running.await() }
            assertEquals(emptyMap(), rig.preferences.read())
            assertEquals(emptySet(), rig.repository.localBudgetIds())
        }

    @Test
    fun anExchangeThatWontStopLeavesTheRestToTheNextStart() {
        val erasure = FakeErasure()
        val rig = runBlocking { signedInRig(erasure).also { assertTrue(it.session.signOutAndClearLocalData()) } }

        runTest { planningExchangeLock.withLock { rig.session.finishErasing(emptyMap()) } }

        assertEquals(uiText(Res.string.session_sign_out_erase_unfinished), rig.session.signOutNotice)
        assertTrue(erasure.pending)
        assertFalse(erasure.databaseEmpty)
    }

    @Test
    fun itCountsAsSigningOutUntilEverythingIsErased() =
        runBlocking {
            val rig = signedInRig(FakeErasure())
            val during = mutableListOf<Boolean>()

            val signedOut =
                rig.session.signOutAndClearLocalData {
                    during += rig.session.isSigningOut
                    during += rig.session.signOutAndClearLocalData()
                    rig.session.finishErasing(emptyMap())
                }

            assertTrue(signedOut)
            assertEquals(listOf(true, false), during, "it can't be started twice")
            assertFalse(rig.session.isSigningOut)
            assertFailsWith<CancellationException> { rig.session.signOutAndClearLocalData { throw CancellationException("Closed") } }
            assertFalse(rig.session.isSigningOut)
        }

    @Test
    fun withAnEncryptedBudgetHereNoCopyLooksLeftBehind() =
        runBlocking {
            val copy = ChangedCopy()
            val erasure = FakeErasure(copies = setOf("budget-1", "budget-2"))
            val vault =
                object : EncryptedBudgetVault by LockedVault {
                    override fun hasStore(budgetId: String) = budgetId == "budget-2"
                }
            val rig = PeopleRig(budgetFiles = copy, vault = vault, erasure = erasure)
            rig.erasedBefore()

            rig.session.removeLeftoverCopies()

            assertEquals(emptyList(), copy.removed + copy.retired)
            assertTrue(erasure.leftoversChecked)
        }

    @Test
    fun aLockedVaultsCopyIsStillInUse() =
        runBlocking {
            val copy = ChangedCopy(changes = 0)
            val rig = PeopleRig(budgetFiles = copy, vault = LockedVault, erasure = FakeErasure(copies = setOf("budget-1")))
            rig.erasedBefore()

            rig.session.removeLeftoverCopies()

            assertEquals(emptyList(), copy.removed + copy.retired)
        }

    /** Every setting an erase forgets, each with a value of the last person's. */
    private fun AppState.useABudget() {
        selectedBudget = "Household"
        selectedBudgetId = "budget-1"
        selectedBudgetEncrypted = true
        cachedBudgetCatalogJson = "budget-1"
        accountPhotos = mapOf("account-1" to "photo")
        defaultTransactionAccountId = "account-1"
        lastTransactionAccountId = "account-1"
        walletCardAccounts = "account-1"
        pinnedCategoryIds = "category-1"
        categoryIconOverrides = "category-1"
        collapsedBudgetSections = "category-1"
        experienceSettingsJson = "budget-1"
        backupLogJson = "budget-1"
        budgetTemplatesJson = "budget-1"
        statementCsvMappingsJson = "account-1"
        reportsBudgetId = "budget-1"
        reportsMonthId = "2020-01"
        selectedReportKindName = ReportKind.NET_WORTH.name
        reportsViews = "budget-1:TABLE"
        encryptedWidgetAmounts = true
        watchSettings = WatchSettings(listOf("category-1"), false, false, false, true, false)
        automaticBackup =
            AutomaticBackupSettings(true, 48, SyncNetwork.ANY, 3, "folder-1", "folder-1", "https://folder-1.example", "folder-1")
        planningSyncBackend = PlanningSyncBackend.FOLDER
        planningSyncFolder = "folder-1"
        planningSyncFolderLabel = "folder-1"
        automationWritesEnabled = true
        automationReadsEnabled = true
        automationReviewFirst = true
        automationBudgets = "budget-1"
        notificationCaptureEnabled = true
        notificationCaptureApps = "account-1"
        biometricBudgetIds = setOf("budget-1")
        exchangeRateFetching =
            ExchangeRateFetching(
                enabled = true,
                server = "https://rates.example",
                checked = "budget-1 2020-01-01 USD EUR",
                fetchedOn = "2020-01-01",
                error = "unreachable",
            )
    }

    /** A value for each kept setting that holds text, none of them naming a budget, account, category or folder. */
    private fun AppState.useAServer() {
        serverUrl = "https://budget.example"
        localServerUrl = "http://192.168.0.2:5006"
        recentServerUrls = "https://budget.example"
        menuPins = "reports"
        startPageName = "REPORTS"
        appLanguage = "de"
        quietHours = "22:00-07:00"
        homeLayout = "Compact"
        backgroundStyle = "Gradient"
        extensionSyncAnswered = setOf("https://budget.example")
        dismissedActualVersions = setOf("26.12.0")
        planningInputsByBudget = mapOf("budget-1" to PlanningInputs(goalMonthly = "200", extraMoney = "Household"))
    }

    @Test
    fun erasedSettingsNameNoBudgetAccountOrCategory() {
        val state = AppState()
        val fresh = state.persistentSettings()
        state.useABudget()
        state.useAServer()
        val used = state.persistentSettings()
        val undecided = used.keys.filter { used[it] == fresh[it] } - SETTINGS_KEPT - SETTINGS_KEPT_PLAIN
        assertEquals(emptyList(), undecided, "forget it in clearErasedBudgets and set it in useABudget, or add it to SETTINGS_KEPT")
        val untried = SETTINGS_KEPT.filter { used[it] == fresh[it] }
        assertEquals(emptyList(), untried, "a kept setting that holds text needs a value in useAServer")
        val keptNaming = used.filterKeys { it in SETTINGS_KEPT + SETTINGS_KEPT_PLAIN }.filterValues { value -> NAMES.any { it in value } }
        assertEquals(emptyMap(), keptNaming, "a kept setting can't hold a budget, account, category or folder")

        state.clearErasedBudgets()

        val erased = state.persistentSettings()
        assertEquals(emptyMap(), erased.filterValues { value -> NAMES.any { it in value } })
        val changed = (erased.keys + fresh.keys).filter { erased[it] != fresh[it] } - SETTINGS_KEPT - SETTINGS_KEPT_PLAIN
        assertEquals(emptyList(), changed, "nothing acts on the next person's budgets")
    }

    private companion object {
        val NAMES = listOf("Household", "budget-1", "account-1", "category-1", "folder-1")

        /** What stays and holds text, as Sign out and erase data says: server addresses and settings that say nothing of a budget. */
        val SETTINGS_KEPT: Set<String> =
            setOf(
                "appLanguage",
                "backgroundStyle",
                "dismissedActualVersions",
                "exchangeRatesServer",
                "extensionSyncAnswered",
                "homeLayout",
                "localServerUrl",
                "menuPins",
                "quietHours",
                "recentServerUrls",
                "serverUrl",
                "startPage",
            )

        /** What stays and holds only a switch, a number, a choice or certificate fingerprints. */
        val SETTINGS_KEPT_PLAIN: Set<String> =
            setOf(
                "accent",
                "actualUnsupported",
                "appIconBadge",
                "appLockDelay",
                "backgroundSyncEnabled",
                "backgroundSyncStopped",
                "balanceAfterSaveEnabled",
                "bankIconsEnabled",
                "bankSyncAlerts",
                "billLeadDays",
                "biometricLockEnabled",
                "budgetCategoryStyle",
                "budgetGroupTotals",
                "budgetHideSpentCategories",
                "budgetStatusColors",
                "cardDueAlerts",
                "colorVision",
                "conflictReviewAlerts",
                "connectionsAsked",
                "cryptoPricesEnabled",
                "encryptedAlertDetails",
                "exchangeRatesEnabled",
                "hasCompletedSyncOnboarding",
                "hasDismissedBudgetHint",
                "hideAmountsGesture",
                "hideAmountsShake",
                "highContrast",
                "interfaceMode",
                "investmentPricesEnabled",
                "keepCategoryOverRules",
                "largeTransactionAlerts",
                "largeTransactionMinor",
                "listPaneFraction",
                "monthStartDay",
                "monthStartPreviousWorkingDay",
                "otherDeviceChangeAlerts",
                "overspendingAlerts",
                "permissionsReviewed",
                "priceRiseAlerts",
                "privacyMaskNames",
                "privacyModeEnabled",
                "readOnlyMode",
                "receiptPhotoAlerts",
                "reduceMotionMode",
                "rejectedEditAlerts",
                "reportsNetWorthRange",
                "reportsPeriodMode",
                "reportsRangeMonths",
                "reportsRangePreset",
                "syncNetwork",
                "syncOnOpen",
                "syncReminders",
                "theme",
                "timeSensitiveBillAlerts",
                "trustedCertificates",
                "uncategorizedAlerts",
                "unlockFailureCount",
                "unlockWait",
                "upcomingBillAlerts",
                "workspace",
            )
    }
}
