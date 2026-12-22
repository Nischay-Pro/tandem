package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.formatDate
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ConflictPresentationTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun conflictActionsRequireReviewingTheExactSavedActualRevision() {
        assertTrue(canResolveReviewedConflict(reviewedRevision = "rev-1", latestRevision = "rev-1"))
        assertFalse(canResolveReviewedConflict(reviewedRevision = null, latestRevision = "rev-1"))
        assertFalse(canResolveReviewedConflict(reviewedRevision = "rev-1", latestRevision = "rev-2"))
        assertTrue(conflictReviewRevisionChanged(reviewedRevision = "rev-1", latestRevision = "rev-2"))
    }

    @Test
    fun replacementConflictForTheSameTransactionStaysOnTheReviewScreen() {
        val replacement = conflictOperation("replacement", "transaction-1", "conflict")

        assertEquals(
            replacement,
            conflictReplacementForRecord(
                listOf(conflictOperation("original", "transaction-1", "superseded"), replacement),
                selectedOperationId = "original",
                recordId = "transaction-1",
            ),
        )
        assertNull(
            conflictReplacementForRecord(
                listOf(replacement),
                selectedOperationId = "replacement",
                recordId = "transaction-1",
            ),
        )
    }

    @Test
    fun conflictComparisonListsEveryChangedTransactionField() {
        val edited =
            Json
                .parseToJsonElement(
                    """{"amount":1250,"payee":"new-payee","category":"medical","date":"2026-11-02","account":"savings","notes":"new note","cleared":true}""",
                ).jsonObject
        val actual =
            Json
                .parseToJsonElement(
                    """{"amount":1000,"payee":"old-payee","category":"food","date":"2026-11-01","account":"checking","notes":"old note","cleared":false}""",
                ).jsonObject

        val differences =
            composed {
                conflictFieldComparisons(
                    edited = edited,
                    actual = actual,
                    names =
                        ConflictFieldNameLookup(
                            payees = mapOf("new-payee" to "Target", "old-payee" to "Costco"),
                            accounts = mapOf("savings" to "Savings", "checking" to "Checking"),
                            categories = mapOf("medical" to "Medical", "food" to "Groceries"),
                        ),
                    formatAmount = { "minor:$it" },
                    formatDate = { it },
                )
            }

        assertEquals(listOf("Amount", "Payee", "Category", "Date", "Account", "Notes", "Cleared"), differences.map { it.label })
        assertEquals(ConflictFieldComparison("Payee", "Target", "Costco"), differences[1])
        assertEquals(ConflictFieldComparison("Category", "Medical", "Groceries"), differences[2])
        assertEquals(ConflictFieldComparison("Cleared", "Cleared", "Uncleared"), differences.last())
    }

    @Test
    fun conflictComparisonOmitsMatchingFieldsAndIdentifiesReconciliationState() {
        val snapshot =
            Json
                .parseToJsonElement(
                    """{"amount":1000,"payee":"market","category":"food","date":"2026-11-01","account":"checking","notes":"same note","cleared":true,"reconciled":true}""",
                ).jsonObject
        val actual =
            Json
                .parseToJsonElement(
                    """{"amount":1000,"payee":"market","category":"food","date":"2026-11-01","account":"checking","notes":"same note","cleared":false}""",
                ).jsonObject

        val differences =
            composed {
                conflictFieldComparisons(
                    edited = snapshot,
                    actual = actual,
                    names =
                        ConflictFieldNameLookup(
                            payees = mapOf("market" to "Market"),
                            categories = mapOf("food" to "Groceries"),
                            accounts =
                                mapOf(
                                    "checking" to "Checking",
                                ),
                        ),
                    formatAmount = { "minor:$it" },
                    formatDate = { it },
                )
            }

        assertEquals(listOf(ConflictFieldComparison("Cleared", "Reconciled", "Uncleared")), differences)
    }

    @Test
    fun conflictComparisonDoesNotLabelUneditedActualFieldsAsTheUsersEdit() {
        val edited = Json.parseToJsonElement("""{"amount":1200,"notes":"old note"}""").jsonObject
        val actual = Json.parseToJsonElement("""{"amount":1500,"notes":"new note"}""").jsonObject

        val differences =
            composed {
                conflictFieldComparisons(
                    edited = edited,
                    actual = actual,
                    names = ConflictFieldNameLookup(),
                    formatAmount = { "minor:$it" },
                    formatDate = { it },
                    userEditedFields = setOf("notes"),
                )
            }

        assertEquals(listOf(ConflictFieldComparison("Notes", "old note", "new note")), differences)
    }

    @Test
    fun keepingThisDeviceShowsTheEditOverActualsLatestVersion() {
        val device = Json.parseToJsonElement("""{"amount":1200,"category":"food"}""").jsonObject
        val actual = Json.parseToJsonElement("""{"amount":900,"category":"dining"}""").jsonObject
        val patch = Json.parseToJsonElement("""{"amount":1200}""").jsonObject
        val categories = mapOf("food" to "Groceries", "dining" to "Dining")

        val kept = checkNotNull(conflictKeptVersion(device, actual, patch))
        val categoryValues =
            composed {
                listOf(
                    conflictCategoryValue(kept, categories),
                    conflictCategoryValue(patch, categories),
                    conflictCategoryValue(device, emptyMap()),
                )
            }

        assertEquals(Json.parseToJsonElement("""{"amount":1200,"category":"dining"}""").jsonObject, kept)
        assertEquals(device, conflictKeptVersion(device, null, patch))
        assertEquals(device, conflictKeptVersion(device, actual, null))
        assertEquals(listOf("Dining", "Uncategorized", "Unavailable"), categoryValues)
    }

    @Test
    fun actualIsNeverShownAsDeletedBeforeTheServerConfirmsIt() {
        val formatAmount: (Long) -> String = { "minor:$it" }

        val texts =
            composed {
                listOf(
                    conflictActualAmountText(false, false, true, null, formatAmount),
                    conflictActualAmountText(false, true, true, null, formatAmount),
                    conflictActualAmountText(true, false, true, null, formatAmount),
                    conflictActualAmountText(true, false, false, 1250, formatAmount),
                )
            }

        assertEquals(listOf("Not checked", "Checking…", "Deleted", "minor:1250"), texts)
    }

    @Test
    fun conflictReasonExplainsDeletionAndChangedFieldsInPlainLanguage() {
        val reasons =
            composed {
                listOf(
                    conflictReasonMessage("delete-versus-edit", listOf("amount"), "DELETE", actualDeleted = false),
                    conflictReasonMessage("deleted-remotely", listOf("\$entity"), "UPDATE", actualDeleted = false),
                    conflictReasonMessage("same-field-edit", listOf("amount", "category"), "UPDATE", actualDeleted = false),
                )
            }

        assertEquals(
            listOf(
                "Actual changed this transaction while you were deleting it.",
                "Actual deleted this transaction while your edit was waiting.",
                "Actual changed the amount and category while your edit was waiting.",
            ),
            reasons,
        )
    }

    @Test
    fun rejectedTransactionReferencesExplainWhatToChooseAgain() {
        val messages =
            composed {
                listOf("category-not-found", "category-hidden", "payee-not-found", "account-closed", "split-transfer-unsupported")
                    .map { rejectedTransactionReferenceMessage(it) }
            }

        assertEquals(
            listOf(
                "This category no longer exists in Actual. Choose another category and try again.",
                "This category is hidden in Actual. Choose another category and try again.",
                "This payee no longer exists in Actual. Choose another payee and try again.",
                "This account is closed in Actual. Choose another account and try again.",
                "A part of this split pays another account. Tandem can’t add a transfer inside a split, so choose another payee " +
                    "for that part, or add it in Actual.",
            ),
            messages,
        )
    }

    @Test
    fun conflictDetailsShowBothVersionsForEachChangedField() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    Row {
                        ConflictValueCard("Your edit", "-$12.00")
                        ConflictValueCard("Actual", "-$15.00")
                    }
                    ConflictComparisonCard(
                        listOf(
                            ConflictFieldComparison("Payee", "Target", "Costco"),
                            ConflictFieldComparison("Category", "Home supplies", "Medical & Dental"),
                            ConflictFieldComparison("Date", "Nov 2, 2026", "Nov 1, 2026"),
                            ConflictFieldComparison("Account", "Savings", "Checking"),
                            ConflictFieldComparison("Notes", "Hardware", "Groceries"),
                            ConflictFieldComparison("Cleared", "Cleared", "Uncleared"),
                        ),
                    )
                }
            }
        }

        composeTestRule.onAllNodesWithText("Your edit", useUnmergedTree = true).assertCountEquals(7)
        composeTestRule.onAllNodesWithText("Actual", useUnmergedTree = true).assertCountEquals(7)
        composeTestRule.onAllNodesWithText("Cleared", useUnmergedTree = true).assertCountEquals(2)
        listOf(
            "-$12.00",
            "-$15.00",
            "Changed details",
            "Payee",
            "Target",
            "Costco",
            "Category",
            "Home supplies",
            "Medical & Dental",
            "Date",
            "Nov 2, 2026",
            "Nov 1, 2026",
            "Account",
            "Savings",
            "Checking",
            "Notes",
            "Hardware",
            "Groceries",
            "Uncleared",
        ).forEach { composeTestRule.onNodeWithText(it).assertExists() }
    }

    @Test
    fun conflictComparisonDisclosureAnnouncesItsStateAndAction() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ConflictComparisonToggle(
                    operationId = "conflicted-edit",
                    comparisons = listOf(ConflictFieldComparison("Amount", "-$12.00", "-$15.00")),
                    actualLabel = "Actual",
                )
            }
        }

        val disclosure = composeTestRule.onNodeWithText("What changed?")
        var semantics = disclosure.fetchSemanticsNode().config
        assertEquals(Role.Button, semantics.getOrNull(SemanticsProperties.Role))
        assertEquals("Collapsed", semantics.getOrNull(SemanticsProperties.StateDescription))
        assertEquals("Show comparison", semantics.getOrNull(SemanticsActions.OnClick)?.label)

        disclosure.performClick()
        composeTestRule.waitForIdle()

        semantics = disclosure.fetchSemanticsNode().config
        assertEquals("Expanded", semantics.getOrNull(SemanticsProperties.StateDescription))
        assertEquals("Hide comparison", semantics.getOrNull(SemanticsActions.OnClick)?.label)
        composeTestRule.onNodeWithText("Amount").assertExists()
    }

    @Test
    fun keepActualActionIsAvailableForAReviewedCachedVersionAndRechecksBeforeDiscarding() {
        var resolutionRequested = false
        val canResolve = canResolveReviewedConflict(reviewedRevision = "revision-1", latestRevision = "revision-1")
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                KeepLastSyncedConflictAction(
                    operationId = "conflicted-edit",
                    reviewedRevision = "",
                    enabled = canResolve,
                    onResolveConflict = { _, _, _ -> resolutionRequested = true },
                )
            }
        }

        composeTestRule.onNodeWithText("Keep Actual’s version").assertIsEnabled().performClick()
        composeTestRule.onNodeWithText("Discard your edit?").assertExists()
        assertFalse(resolutionRequested)
    }

    @Test
    fun cancellingKeepLastSyncedConfirmationKeepsTheConflictEdit() {
        var editDiscarded = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                KeepLastSyncedConflictAction(
                    operationId = "conflicted-edit",
                    reviewedRevision = "revision-1",
                    enabled = true,
                    onResolveConflict = { _, keepYourEdit, _ ->
                        if (!keepYourEdit) editDiscarded = true
                    },
                )
            }
        }

        composeTestRule.onNodeWithText("Keep Actual’s version").performClick()
        composeTestRule.onNodeWithText("Discard your edit?").assertExists()
        composeTestRule.onNodeWithText("Keep editing").performClick()

        composeTestRule.onNodeWithText("Discard your edit?").assertDoesNotExist()
        assertFalse(editDiscarded)
    }

    @Test
    fun confirmingKeepActualDiscardsTheEditOnlyAfterConfirmation() {
        var editDiscarded = false
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                KeepLastSyncedConflictAction(
                    operationId = "conflicted-edit",
                    reviewedRevision = "revision-1",
                    enabled = true,
                    onResolveConflict = { _, keepYourEdit, _ ->
                        if (!keepYourEdit) editDiscarded = true
                    },
                )
            }
        }

        composeTestRule.onNodeWithText("Keep Actual’s version").performClick()
        assertFalse(editDiscarded)
        composeTestRule.onNodeWithText("Discard edit").performClick()

        assertTrue(editDiscarded)
    }

    private fun <T : Any> composed(content: @Composable () -> T): T {
        lateinit var result: T
        composeTestRule.setContent { result = content() }
        composeTestRule.waitForIdle()
        return result
    }

    private fun conflictOperation(
        operationId: String,
        recordId: String,
        status: String,
    ) = OutboxOperationEntity(
        operationId = operationId,
        idempotencyKey = "key-$operationId",
        budgetId = "budget-1",
        recordType = "transaction",
        recordId = recordId,
        action = "UPDATE",
        baseRevision = "revision-1",
        baseSnapshotJson = "{}",
        patchJson = "{}",
        optimisticJson = "{}",
        optimisticRecordDate = null,
        optimisticAccountId = null,
        optimisticCategoryId = null,
        optimisticPayeeId = null,
        optimisticAmountMinor = null,
        optimisticBudgetMonth = null,
        status = status,
        attemptCount = 0,
        serverOperationId = null,
        lastErrorCode = null,
        createdAtEpochMs = 0,
        updatedAtEpochMs = 0,
    )
}
