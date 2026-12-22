package app.tandemforactual.ui.feature.accounts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.RemoteBudgetRecord
import app.tandemforactual.data.store.applyFullSnapshot
import app.tandemforactual.data.store.readBudgetMutationQueue
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.core.session.BudgetReorderKind
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.decodeBudgetReorderQueue
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.record
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CloseAccountDialogTest {
    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val composeTestRule = createComposeRule()

    @Test
    fun anAccountAtZeroTodayWithAFutureTransactionAsksWhereItsBalanceGoesAndCloses() {
        val database = databases.open()
        val repository = LocalBudgetRepository(database) { 100L }
        seedFutureTransaction(database, repository)
        val session = TandemMobileSession(TandemApiClient(), database, { 100L })
        val state = AppState().apply { selectedBudgetId = BUDGET }
        val card = LiveAccountSummary("card", "Card", 0L, AccountKind.OTHER, false)
        val checking = LiveAccountSummary("checking", "Checking", 10_000L, AccountKind.OTHER, false)
        var closed = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                var transferAccountId by remember { mutableStateOf("") }
                var transferCategoryId by remember { mutableStateOf("") }
                CloseAccountDialog(
                    liveAccount = card,
                    liveAccounts = listOf(card, checking),
                    transferAccountId = transferAccountId,
                    onTransferAccountIdChange = { transferAccountId = it },
                    transferCategoryId = transferCategoryId,
                    onTransferCategoryIdChange = { transferCategoryId = it },
                    onClose = { closed = true },
                    state = state,
                    mobileSession = session,
                    navigation = noNavigation(),
                    scope = rememberCoroutineScope(),
                )
            }
        }

        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasText("Transfer balance to")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule
            .onNodeWithText(
                "in future-dated transactions, so its balance needs to go somewhere",
                substring = true,
            ).assertExists()
        composeTestRule.onNodeWithText("Close account").assertIsNotEnabled()
        composeTestRule.onNodeWithText("Choose account").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Checking").performClick()
        composeTestRule.onNodeWithText("Close account").assertIsEnabled().performClick()
        composeTestRule.waitUntil(5_000) { closed }

        val close =
            runBlocking { repository.readBudgetMutationQueue() }
                .items
                .flatMap { decodeBudgetReorderQueue(it.patchJson).moves }
                .single { it.kind == BudgetReorderKind.CLOSE_ACCOUNT }
        assertEquals("card", close.itemId)
        assertEquals(
            "checking",
            Json
                .parseToJsonElement(close.payloadJson!!)
                .jsonObject["transferAccountId"]!!
                .jsonPrimitive.content,
        )
    }

    @Test
    fun aBalanceThatLeavesTheBudgetNeedsACategoryBeforeTheAccountCloses() {
        val database = databases.open()
        val repository = LocalBudgetRepository(database) { 100L }
        seedFutureTransaction(database, repository)
        val session =
            TandemMobileSession(TandemApiClient(), database, { 100L }).apply {
                categoryRecords = listOf(record("category", "investing", "Investing", """{"id":"investing","name":"Investing"}"""))
            }
        val state = AppState().apply { selectedBudgetId = BUDGET }
        val card = LiveAccountSummary("card", "Card", 0L, AccountKind.OTHER, false)
        val brokerage = LiveAccountSummary("brokerage", "Brokerage", 10_000L, AccountKind.OTHER, true)
        var categoryId by mutableStateOf("")
        var closed = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CloseAccountDialog(
                    liveAccount = card,
                    liveAccounts = listOf(card, brokerage),
                    transferAccountId = "brokerage",
                    onTransferAccountIdChange = {},
                    transferCategoryId = categoryId,
                    onTransferCategoryIdChange = { categoryId = it },
                    onClose = { closed = true },
                    state = state,
                    mobileSession = session,
                    navigation = noNavigation(),
                    scope = rememberCoroutineScope(),
                )
            }
        }

        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasText("Budget category")).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.onNodeWithText("Close account").assertIsNotEnabled()
        composeTestRule.onNodeWithText("Choose category").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Uncategorized").assertDoesNotExist()
        composeTestRule.onNodeWithText("Investing").performClick()
        composeTestRule.waitUntil(5_000) { categoryId == "investing" }
        composeTestRule.onNodeWithText("Close account").assertIsEnabled().performClick()
        composeTestRule.waitUntil(5_000) { closed }
    }

    @Test
    fun onlyABalanceThatLeavesTheBudgetNeedsACategory() {
        val checking = LiveAccountSummary("checking", "Checking", 1L, AccountKind.OTHER, false)
        val house = LiveAccountSummary("house", "House", 1L, AccountKind.OTHER, true)
        assertTrue(closingNeedsCategory(checking, house))
        assertFalse(closingNeedsCategory(checking, checking))
        assertFalse(closingNeedsCategory(house, checking))
        assertFalse(closingNeedsCategory(checking, null))
    }

    private fun seedFutureTransaction(
        database: TandemDatabase,
        repository: LocalBudgetRepository,
    ) {
        runBlocking {
            repository.applyFullSnapshot(
                budgetId = BUDGET,
                generation = "generation-1",
                cursor = "cursor-1",
                expectedCheckpoint = null,
                records = listOf(futureTransaction()),
            )
            AppPreferencesStore(database).putValue(
                "internal:budget-cache-owner-v1",
                """{"serverUrl":"https://old.example.test","principalId":"principal-old"}""",
            )
        }
    }

    private fun noNavigation() =
        AppNavigation(
            {},
            reset = {},
            replaceTop = {},
            newTransaction = {},
            selectTab = {},
            back = {},
            backToList = {},
        )

    private fun futureTransaction() =
        RemoteBudgetRecord(
            budgetId = BUDGET,
            recordType = "transaction",
            recordId = "future-1",
            revision = "revision-1",
            bodyJson = """{"id":"future-1","amount":2500,"date":"2099-01-01","account":"card"}""",
            generation = "generation-1",
            recordDate = "2099-01-01",
            accountId = "card",
            amountMinor = 2_500L,
            budgetMonth = "2099-01",
        )
}
