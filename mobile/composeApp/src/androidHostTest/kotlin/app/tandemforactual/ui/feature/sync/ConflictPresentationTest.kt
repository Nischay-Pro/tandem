package app.tandemforactual.ui.feature.sync

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import app.tandemforactual.ui.core.HIDDEN_AMOUNT
import app.tandemforactual.ui.core.MASKED_NAME
import app.tandemforactual.ui.core.format.formatAmount
import app.tandemforactual.ui.core.format.formatDate
import app.tandemforactual.ui.core.state.AppState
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

    private fun hiddenDifferences(
        edited: String,
        actual: String,
        privacy: ConflictPrivacy,
    ): List<ConflictFieldComparison> =
        composed {
            conflictFieldComparisons(
                edited = Json.parseToJsonElement(edited).jsonObject,
                actual = Json.parseToJsonElement(actual).jsonObject,
                names =
                    ConflictFieldNameLookup(
                        payees = mapOf("a" to "Target", "b" to "Costco"),
                        categories = mapOf("food" to "Groceries"),
                        accounts = mapOf("checking" to "Checking"),
                    ),
                formatAmount = { "minor:$it" },
                formatDate = { it },
                privacy = privacy,
            )
        }

    private val amountOnly = """{"amount":%d,"payee":"a","category":"food","account":"checking"}"""
    private val nameOnly = """{"amount":1000,"payee":"%s","category":"food","account":"checking"}"""

    @Test
    fun anAmountOnlyConflictKeepsItsRowWhenAmountsAreHidden() {
        val edited = amountOnly.format(1250)
        val actual = amountOnly.format(1000)
        val shown = hiddenDifferences(edited, actual, ConflictPrivacy(hideAmounts = false, hideNames = false)).single()
        assertEquals(ConflictFieldComparison("Amount", "minor:1250", "minor:1000"), shown)
        assertFalse(shown.hiddenDifference)
        val hidden = hiddenDifferences(edited, actual, ConflictPrivacy(hideAmounts = true, hideNames = false)).single()
        assertEquals(ConflictFieldComparison("Amount", HIDDEN_AMOUNT, HIDDEN_AMOUNT, differs = true), hidden)
        assertTrue(hidden.hiddenDifference)
        val namesOnly = hiddenDifferences(edited, actual, ConflictPrivacy(hideAmounts = false, hideNames = true)).single()
        assertEquals("minor:1250", namesOnly.editedValue)
        assertFalse(namesOnly.hiddenDifference)
    }

    @Test
    fun aNameOnlyConflictKeepsItsRowWhenNamesAreHidden() {
        val edited = nameOnly.format("a")
        val actual = nameOnly.format("b")
        val hiddenAmountsOnly = hiddenDifferences(edited, actual, ConflictPrivacy(hideAmounts = true, hideNames = false)).single()
        assertEquals(ConflictFieldComparison("Payee", "Target", "Costco"), hiddenAmountsOnly)
        val hidden = hiddenDifferences(edited, actual, ConflictPrivacy(hideAmounts = true, hideNames = true)).single()
        assertEquals(ConflictFieldComparison("Payee", MASKED_NAME, MASKED_NAME, differs = true), hidden)
        assertTrue(hidden.hiddenDifference)
    }

    @Test
    fun aMixedConflictKeepsEveryRowAndHidesEachKind() {
        val edited = """{"amount":1250,"payee":"a","category":"food","account":"checking"}"""
        val actual = """{"amount":1000,"payee":"b","category":"food","account":"checking"}"""
        val rows = hiddenDifferences(edited, actual, ConflictPrivacy(hideAmounts = true, hideNames = false))
        assertEquals(listOf("Amount", "Payee"), rows.map { it.label })
        assertEquals(listOf(true, false), rows.map { it.hiddenDifference })
        val both = hiddenDifferences(edited, actual, ConflictPrivacy(hideAmounts = true, hideNames = true))
        assertEquals(listOf(true, true), both.map { it.hiddenDifference })
        assertEquals(listOf("Amount", "Payee"), hiddenDifferences(edited, actual, ConflictPrivacy(false, false)).map { it.label })
        assertTrue(hiddenDifferences(edited, edited, ConflictPrivacy(hideAmounts = true, hideNames = true)).isEmpty())
    }

    @Test
    fun theTableSaysWhenHiddenValuesDiffer() {
        val hidden = ConflictFieldComparison("Amount", HIDDEN_AMOUNT, HIDDEN_AMOUNT, differs = true)
        val plain = ConflictFieldComparison("Payee", "Target", "Costco")
        var rows = listOf(plain)
        var version by mutableIntStateOf(0)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                version.let { ConflictCompareTable(rows, "Actual") }
            }
        }
        composeTestRule.onAllNodesWithText("Hidden values differ", substring = true).assertCountEquals(0)
        rows = listOf(hidden, plain)
        version++
        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText("Hidden values differ", substring = true).assertCountEquals(1)
    }

    @Test
    fun theConflictPrivacyFollowsTheSettings() {
        val state = AppState()
        state.privacyMaskNames = true
        assertEquals("Costco", state.conflictPrivacy.name("Costco"))
        assertEquals("minor:5", state.conflictPrivacy.amount("minor:5"))
        state.privacyModeEnabled = true
        assertEquals(MASKED_NAME, state.conflictPrivacy.name("Costco"))
        assertEquals(HIDDEN_AMOUNT, state.conflictPrivacy.amount("minor:5"))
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
                "This category no longer exists. Choose another.",
                "This category is hidden in Actual. Choose another.",
                "This payee no longer exists. Choose another.",
                "This account is closed in Actual. Choose another.",
                "A split can’t contain a transfer. Choose another payee.",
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

    private val content = mutableStateOf<@Composable () -> Unit>({})
    private var started = false

    private fun show(body: @Composable () -> Unit) {
        content.value = body
        if (!started) {
            started = true
            composeTestRule.setContent { content.value() }
        }
        composeTestRule.waitForIdle()
    }

    private fun <T : Any> composed(body: @Composable () -> T): T {
        lateinit var result: T
        show { result = body() }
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

    @Test
    fun notesFollowHideNamesAndHideAmountsLikeTheNewerVersionPath() {
        val note = "- Reassigned \$5.00 from Food → Fun on 2026-12-01"
        val shown = ConflictPrivacy(hideAmounts = false, hideNames = false)
        val amountsHidden = ConflictPrivacy(hideAmounts = true, hideNames = false)
        val namesHidden = ConflictPrivacy(hideAmounts = true, hideNames = true)

        assertEquals(note, shown.note(note))
        assertEquals("- Reassigned $HIDDEN_AMOUNT from Food → Fun on 2026-12-01", amountsHidden.note(note))
        assertEquals(MASKED_NAME, namesHidden.note(note))
    }

    @Test
    fun theConflictTableMasksNotesButStillListsThemWhenTheyDiffer() {
        val edited = Json.parseToJsonElement("""{"notes":"Paid Dana back"}""").jsonObject
        val actual = Json.parseToJsonElement("""{"notes":"Paid Sam back"}""").jsonObject

        val notes =
            composed {
                conflictFieldComparisons(
                    edited = edited,
                    actual = actual,
                    names = ConflictFieldNameLookup(),
                    formatAmount = { "minor:$it" },
                    formatDate = { it },
                    userEditedFields = setOf("notes"),
                    privacy = ConflictPrivacy(hideAmounts = true, hideNames = true),
                )
            }

        assertEquals(listOf(ConflictFieldComparison("Notes", MASKED_NAME, MASKED_NAME, differs = true)), notes)
    }
}
