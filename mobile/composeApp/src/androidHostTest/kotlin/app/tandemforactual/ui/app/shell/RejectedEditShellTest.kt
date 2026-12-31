@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.app.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import app.tandemforactual.api.client.createBudgetAccount
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.data.planning.TransactionTemplate
import app.tandemforactual.ui.core.INCOME
import app.tandemforactual.ui.core.SPENDING
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.EncryptedActualServer
import app.tandemforactual.ui.core.session.SEALED_COPY_PASSWORD
import app.tandemforactual.ui.core.session.planning.loadDraftPhoto
import app.tandemforactual.ui.core.session.planning.loadReceiptPhoto
import app.tandemforactual.ui.core.session.planning.saveReceiptPhoto
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.session.transactions.OFFLINE_BUDGET
import app.tandemforactual.ui.core.session.transactions.OFFLINE_WAIT_MILLIS
import app.tandemforactual.ui.core.session.transactions.OfflineDevice
import app.tandemforactual.ui.core.session.transactions.onOfflineDevice
import app.tandemforactual.ui.core.session.transactions.turnedDownNotice
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.core.state.AppRouteEntry
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.NewSplitPart
import app.tandemforactual.ui.core.state.ensureSubmissionId
import app.tandemforactual.ui.core.state.formatAmount
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.ui.DraftPhotoUpkeep
import app.tandemforactual.ui.design.feedback.TandemHaptics
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.transactions.components.applyTemplate
import app.tandemforactual.ui.feature.transactions.receipt.fillNewTransaction
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.discard_changes_confirm
import app.tandemforactual.ui.generated.resources.discard_changes_dismiss
import app.tandemforactual.ui.generated.resources.session_transaction_added
import app.tandemforactual.ui.generated.resources.sync_rejected_edit
import app.tandemforactual.ui.generated.resources.sync_rejected_remove_new
import app.tandemforactual.ui.generated.resources.sync_rejected_title
import app.tandemforactual.ui.generated.resources.sync_review
import app.tandemforactual.ui.generated.resources.sync_uncertain_heading_discarded
import app.tandemforactual.ui.generated.resources.templates_save_transaction
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.junit.After
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private val PHOTO = byteArrayOf(1, 2, 3)

/** Editing a refused entry through the real shell: its pages, its navigation and the transaction sheet. */
@RunWith(RobolectricTestRunner::class)
class RejectedEditShellTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val restoration = StateRestorationTester(composeTestRule)
    private val server = EncryptedActualServer()
    private var device by mutableStateOf<OfflineDevice?>(null)
    private val devices = mutableListOf<OfflineDevice>()
    private lateinit var state: AppState
    private lateinit var navigation: AppNavigation
    private lateinit var shell: AppShellState
    private lateinit var checking: String
    private lateinit var savings: String

    @After
    fun close() {
        device = null
        composeTestRule.waitForIdle()
        runBlocking {
            devices.forEach {
                it.session.stopWork()
                it.database.close()
            }
        }
    }

    @Test
    fun editFromTheNoticeFillsTheFormAndSavingReplacesTheEntry() {
        val write = startWithARejectedEntry()

        tap(Res.string.sync_review)
        tap(Res.string.sync_rejected_edit)

        assertFilled(write)
        saveIntoSavings()
        assertReplacedOnce()
        assertLandedOn(AppRoute.HOME)
        awaitUntil {
            val notices = checkNotNull(device).session.transactions.undoNotices
            notices.any { it.message == uiText(Res.string.session_transaction_added) }
        }
    }

    @Test
    fun editFromSyncCenterFillsTheFormAndSavingReplacesTheEntry() {
        val write = startWithARejectedEntry(AppRoute.SYNC_CENTER)

        scrollTo(Res.string.sync_rejected_title)
        tap(Res.string.sync_rejected_title)
        tap(Res.string.sync_rejected_edit)

        assertFilled(write)
        composeTestRule.runOnIdle {
            val session = checkNotNull(device).session
            assertNull(session.transactions.turnedDownNotice(OFFLINE_BUDGET, session.pendingWrites))
        }
        saveIntoSavings()
        assertReplacedOnce()
        assertLandedOn(AppRoute.SYNC_CENTER)
    }

    @Test
    fun replacingOneOfTwoRejectedEntriesGoesBackAndKeepsTheOther() {
        val write = startWithARejectedEntry(AppRoute.SYNC_CENTER, alsoNotes = "Fuel")
        review(write)
        tap(Res.string.sync_rejected_edit)
        assertFilled(write)

        saveIntoSavings()

        assertLandedOn(AppRoute.SYNC_CENTER)
        awaitUntil { checkNotNull(device).session.pendingWrites.count { it.status == "rejected" } == 1 }
        composeTestRule.runOnIdle {
            val left = checkNotNull(device).session.pendingWrites.single { it.status == "rejected" }
            assertTrue("Fuel" in left.patchJson)
        }
    }

    @Test
    fun aFormRestoredAfterItsEntryWasStoredClosesPastTheReviewPage() {
        val write = startWithARejectedEntry(AppRoute.SYNC_CENTER)
        review(write)
        tap(Res.string.sync_rejected_edit)
        assertFilled(write)

        // The app ends between storing the replacement and closing the form.
        runBlocking {
            val id = composeTestRule.runOnIdle { state.ensureSubmissionId() }
            assertTrue(checkNotNull(device).save(savings, "Groceries", replaces = write.operationId, operationId = id))
        }
        restoration.emulateSavedInstanceStateRestore()

        assertLandedOn(AppRoute.SYNC_CENTER)
    }

    @Test
    fun removingARejectedEntryByHandStillSaysItWasDiscarded() {
        val write = startWithARejectedEntry(AppRoute.SYNC_CENTER)
        review(write)

        tap(Res.string.sync_rejected_remove_new)
        tap(Res.string.sync_rejected_remove_new)

        awaitUntil { composeTestRule.onAllNodes(discardedHeading()).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun theFilledFormSurvivesRotationAndStillReplacesTheEntry() {
        val write = startWithARejectedEntry()
        tap(Res.string.sync_review)
        tap(Res.string.sync_rejected_edit)
        assertFilled(write)

        restoration.emulateSavedInstanceStateRestore()

        assertFilled(write)
        saveIntoSavings()
        assertReplacedOnce()
    }

    @Test
    fun theFilledFormSurvivesTheAppBeingKilled() {
        val write = startWithARejectedEntry()
        runBlocking { checkNotNull(device).session.saveReceiptPhoto(OFFLINE_BUDGET, listOf(write.recordId), PHOTO) }
        tap(Res.string.sync_review)
        tap(Res.string.sync_rejected_edit)
        assertFilled(write)

        // Only what the device keeps of the draft survives the app.
        val id = composeTestRule.runOnIdle { state.newTransactionSubmissionId }
        if (id.isNotBlank()) awaitUntil { runBlocking { checkNotNull(device).session.loadDraftPhoto(OFFLINE_BUDGET, id) != null } }
        composeTestRule.runOnIdle { state.transactionReceiptPhoto = null }
        val killed = checkNotNull(device)
        val restarted =
            runBlocking {
                killed.session.stopWork()
                OfflineDevice(server, killed.database).also { it.open() }
            }
        devices.clear()
        devices += restarted
        composeTestRule.runOnIdle { device = restarted }
        restoration.emulateSavedInstanceStateRestore()

        assertFilled(write)
        awaitUntil { state.transactionReceiptPhoto != null }
        saveIntoSavings()
        assertReplacedOnce()
        assertPhotoOnTheEntry()
    }

    @Test
    fun anUnfinishedDraftIsOnlyReplacedAfterAsking() {
        val write = startWithARejectedEntry()
        composeTestRule.runOnIdle {
            ShellNavigator(shell, state, MainScope(), true).newTransaction(savings)
            state.transactionNotes = "Fuel"
        }

        tap(Res.string.sync_review)
        tap(Res.string.sync_rejected_edit)
        tap(Res.string.discard_changes_dismiss)

        composeTestRule.runOnIdle {
            assertEquals("Fuel", state.transactionNotes)
            assertEquals("", state.replacesOperationId)
        }
        tap(Res.string.sync_rejected_edit)
        tap(Res.string.discard_changes_confirm)

        assertFilled(write)
        composeTestRule.runOnIdle { assertEquals(1, shell.backStack.count { it.route == AppRoute.NEW_TRANSACTION }) }
        saveIntoSavings()
        assertReplacedOnce()
    }

    @Test
    fun editKeepsTheSplitAndTheReceiptPhoto() {
        val write = startWithARejectedEntry(splitLines = listOf(NewSplitPart(-1000L, "", "first"), NewSplitPart(-250L, "", "second")))
        runBlocking { checkNotNull(device).session.saveReceiptPhoto(OFFLINE_BUDGET, listOf(write.recordId), PHOTO) }

        tap(Res.string.sync_review)
        tap(Res.string.sync_rejected_edit)

        awaitForm()
        composeTestRule.runOnIdle {
            assertEquals(listOf("first", "second"), state.transactionSplit?.lines?.map { it.notes })
            assertContentEquals(PHOTO, state.transactionReceiptPhoto)
        }
        saveIntoSavings()
        awaitSent()
        assertPhotoOnTheEntry()
    }

    @Test
    fun editKeepsAnIncomeAnIncome() {
        val write = startWithARejectedEntry(amount = "12.50")

        tap(Res.string.sync_review)
        tap(Res.string.sync_rejected_edit)

        awaitForm()
        composeTestRule.runOnIdle {
            assertEquals(INCOME, state.transactionType)
            assertEquals(write.operationId, state.replacesOperationId)
        }
    }

    @Test
    fun aTemplateOverTheFilledFormMakesItANewEntry() {
        val write = startWithARejectedEntry()
        tap(Res.string.sync_review)
        tap(Res.string.sync_rejected_edit)
        assertFilled(write)

        composeTestRule.runOnIdle {
            state.applyTemplate(TransactionTemplate("fuel", null, "Fuel", 900L, false, null, null, savings), emptyList())
        }

        assertAddedBesideTheRejectedEntry(write)
    }

    @Test
    fun aReceiptReadOverTheFilledFormMakesItANewEntry() {
        val write = startWithARejectedEntry()
        tap(Res.string.sync_review)
        tap(Res.string.sync_rejected_edit)
        assertFilled(write)

        composeTestRule.runOnIdle { runBlocking { fillNewTransaction(state, checkNotNull(device).session, 900L, null) } }

        assertAddedBesideTheRejectedEntry(write)
    }

    @Test
    fun aPhotoThatFillsNothingKeepsTheLink() {
        val write = startWithARejectedEntry()
        tap(Res.string.sync_review)
        tap(Res.string.sync_rejected_edit)
        assertFilled(write)

        composeTestRule.runOnIdle {
            state.transactionReceiptPhoto = PHOTO
            state.ensureSubmissionId()
            runBlocking { fillNewTransaction(state, checkNotNull(device).session, null, null) }
        }

        saveIntoSavings()
        assertReplacedOnce()
        assertPhotoOnTheEntry()
    }

    @Test
    fun openingAnotherFormForgetsTheLinkAndItsMarks() {
        startWithARejectedEntry()
        composeTestRule.runOnIdle {
            state.replacesOperationId = "left"
            state.replacedCategoryGone = true
            navigation.open(AppRoute.EDIT_TRANSACTION)
        }
        awaitUntil { shell.backStack.last().route == AppRoute.EDIT_TRANSACTION }

        composeTestRule.runOnIdle {
            assertEquals("", state.replacesOperationId)
            assertFalse(state.replacedCategoryGone)
        }
    }

    private fun assertAddedBesideTheRejectedEntry(write: OutboxOperationEntity) {
        saveIntoSavings()
        // The form closes once the entry is stored; sent, it leaves the writes that are waiting.
        awaitUntil {
            shell.backStack.last().route != AppRoute.NEW_TRANSACTION &&
                checkNotNull(device).session.pendingWrites.all { it.operationId == write.operationId || it.status == "discarded" }
        }
        composeTestRule.runOnIdle {
            val waiting = checkNotNull(device).session.pendingWrites.filter { it.status != "discarded" }
            assertEquals(listOf(write.operationId), waiting.map { it.operationId })
        }
        runBlocking {
            onOfflineDevice(server) { other -> assertEquals(1, other.session.transactionRecords.size) }
        }
    }

    private fun assertPhotoOnTheEntry() {
        runBlocking {
            val session = checkNotNull(device).session
            session.loadLocalRecords(OFFLINE_BUDGET)
            val parent = session.transactionRecords.single { "Groceries" in it.recordBody().toString() }
            assertContentEquals(PHOTO, session.loadReceiptPhoto(OFFLINE_BUDGET, listOf(parent.recordId)))
        }
    }

    private fun review(write: OutboxOperationEntity) {
        composeTestRule.runOnIdle {
            state.selectedConflictOperationId = write.operationId
            navigation.open(AppRoute.UNCERTAIN_WRITE)
        }
        awaitUntil { shell.backStack.last().route == AppRoute.UNCERTAIN_WRITE }
    }

    private fun discardedHeading() = hasText(runBlocking { getString(Res.string.sync_uncertain_heading_discarded) }, substring = true)

    /** The form is gone, [pages] are left as they were before the review page, and nothing reads as discarded. */
    private fun assertLandedOn(vararg pages: AppRoute) {
        awaitUntil { shell.backStack.none { it.route == AppRoute.NEW_TRANSACTION } }
        composeTestRule.runOnIdle { assertEquals(pages.toList(), shell.backStack.map { it.route }) }
        composeTestRule.onAllNodes(discardedHeading()).assertCountEquals(0)
    }

    private fun awaitUntil(done: () -> Boolean) {
        composeTestRule.waitUntil(OFFLINE_WAIT_MILLIS) {
            composeTestRule.waitForIdle()
            done()
        }
    }

    private fun startWithARejectedEntry(
        page: AppRoute = AppRoute.HOME,
        splitLines: List<NewSplitPart>? = null,
        amount: String = "-12.50",
        alsoNotes: String? = null,
    ): OutboxOperationEntity {
        val write =
            runBlocking {
                val phone = OfflineDevice(server).also { devices += it }
                phone.open()
                checking = phone.account("Checking")
                savings = phone.account("Savings")
                phone.rejected(checking, splitLines, amount, alsoNotes)
            }
        device = devices.single()
        restoration.setContent { device?.let { Shell(it, page) } }
        composeTestRule.waitForIdle()
        return write
    }

    private suspend fun OfflineDevice.account(name: String): String {
        val id = api.createBudgetAccount(OFFLINE_BUDGET, name, false, null, SEALED_COPY_PASSWORD)
        session.synchronize(OFFLINE_BUDGET, SEALED_COPY_PASSWORD)
        return id
    }

    @Composable
    private fun Shell(
        phone: OfflineDevice,
        page: AppRoute,
    ) {
        val appState =
            rememberSaveable(saver = AppState.Saver) {
                AppState().apply {
                    selectedBudgetId = OFFLINE_BUDGET
                    encryptedPassword = SEALED_COPY_PASSWORD
                    hasCompletedSyncOnboarding = true
                }
            }
        val appShell = rememberAppShellState()
        state = appState
        shell = appShell
        val started = rememberSaveable { mutableStateOf(false) }
        if (!started.value) {
            appShell.backStack.clear()
            appShell.backStack.add(AppRouteEntry(page, 1))
            started.value = true
        }
        val session = phone.session
        val context =
            ShellContext(
                testShellEnvironment(),
                appState,
                appShell,
                remember { BudgetScopedShellState() },
                session,
                ShellNavigator(appShell, appState, rememberCoroutineScope(), true),
                rememberSaveableStateHolder(),
                LocalUriHandler.current,
                TandemHaptics(LocalHapticFeedback.current, enabled = false),
            )
        navigation = context.navigation
        NavigationEffects(context)
        RouteEntryEffects(context)
        LiveDataEffects(context)
        DraftPhotoUpkeep(appState, session)
        TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
            ShellFrame(context, isAppInForeground = true)
        }
    }

    /** Taps [label] once it is on screen, then gives whatever the tap started its frames. */
    private fun tap(label: StringResource) {
        val text = runBlocking { getString(label) }
        val matcher = if (label == Res.string.templates_save_transaction) hasContentDescription(text) else hasText(text)
        composeTestRule.waitUntil(OFFLINE_WAIT_MILLIS) {
            composeTestRule.waitForIdle()
            composeTestRule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
        val node = composeTestRule.onAllNodes(matcher).let { it[it.fetchSemanticsNodes().lastIndex] }
        // Only the rejected page's button can sit below the fold.
        if (label == Res.string.sync_rejected_edit) node.performScrollTo()
        // Through semantics: a row scrolled to the foot sits under the bottom bar.
        node.performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.waitForIdle()
    }

    private fun scrollTo(label: StringResource) {
        val text = runBlocking { getString(label) }
        composeTestRule.waitUntil(OFFLINE_WAIT_MILLIS) {
            composeTestRule.waitForIdle()
            composeTestRule.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText(text))
    }

    private fun awaitForm() {
        composeTestRule.waitUntil(OFFLINE_WAIT_MILLIS) {
            composeTestRule.waitForIdle()
            shell.backStack.last().route == AppRoute.NEW_TRANSACTION
        }
        composeTestRule.mainClock.advanceTimeBy(1_000L)
        composeTestRule.waitForIdle()
    }

    private fun assertFilled(write: OutboxOperationEntity) {
        awaitForm()
        composeTestRule.runOnIdle {
            assertEquals(state.formatAmount(1250L), state.transactionAmount)
            assertEquals("Groceries", state.transactionNotes)
            assertEquals("2026-11-12", state.transactionDate)
            assertEquals(SPENDING, state.transactionType)
            assertEquals(write.operationId, state.replacesOperationId)
        }
        composeTestRule.onAllNodes(hasText("Groceries")).let { assertEquals(1, it.fetchSemanticsNodes().size) }
    }

    private fun saveIntoSavings() {
        composeTestRule.runOnIdle {
            state.newTransactionAccountId = savings
            state.transactionAccount = "Savings"
            // Save asks for the category the refused entry never had.
            val food = checkNotNull(device).session.categoryRecords.first()
            state.newTransactionCategoryId = food.recordId
            state.transactionCategory = "Food"
            state.transactionSplit =
                state.transactionSplit?.let { split ->
                    split.copy(lines = split.lines.map { it.copy(categoryId = food.recordId, categoryName = "Food") })
                }
        }
        tap(Res.string.templates_save_transaction)
    }

    private fun awaitSent() = awaitUntil { checkNotNull(device).session.pendingWrites.all { it.status == "discarded" } }

    private fun assertReplacedOnce() {
        awaitSent()
        runBlocking {
            onOfflineDevice(server) { other -> assertEquals(1, other.session.transactionRecords.size) }
        }
    }
}
