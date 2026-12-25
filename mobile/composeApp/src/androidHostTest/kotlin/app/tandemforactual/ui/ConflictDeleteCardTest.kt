package app.tandemforactual.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.tandemforactual.data.database.OutboxOperationEntity
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.sync.ConflictFieldComparison
import app.tandemforactual.ui.feature.sync.ConflictFieldNameLookup
import app.tandemforactual.ui.feature.sync.ConflictReviewState
import app.tandemforactual.ui.feature.sync.ConflictVersionChoice
import app.tandemforactual.ui.feature.sync.actualChangesAgainstDelete
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ConflictDeleteCardTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun deletingAgainstAnEditShowsWhatActualChanged() {
        val actual = Json.parseToJsonElement("""{"id":"t1","amount":-6400,"notes":"Abschlag Strom"}""").jsonObject
        show(listOf(ConflictFieldComparison("Notes", "No notes", "Abschlag Strom")), actual)

        composeTestRule.onNodeWithText("Notes · Abschlag Strom").assertExists()
        composeTestRule.onNodeWithText("Remove this transaction from Actual").assertExists()
    }

    @Test
    fun anUnchangedActualKeepsItsCategoryLine() {
        val actual = Json.parseToJsonElement("""{"id":"t1","amount":-6400}""").jsonObject
        show(emptyList(), actual)

        composeTestRule.onNodeWithText("Category · Unavailable").assertExists()
    }

    @Test
    fun hiddenNamesNeverShowTheChangedNote() {
        val state = hiding(names = true)

        val changes = changesFor(state, """{"id":"t1","notes":"Wasser"}""", """{"id":"t1","notes":"Abschlag Strom"}""")

        assertEquals(listOf("Notes"), changes.map { it.label })
        assertTrue(changes.none { "Abschlag Strom" in it.actualValue || "Wasser" in it.editedValue })
    }

    @Test
    fun hiddenAmountsStillListAChangedAmount() {
        val state = hiding(names = false)

        val changes = changesFor(state, """{"id":"t1","amount":-6400}""", """{"id":"t1","amount":-7200}""")

        assertEquals(listOf("Amount"), changes.map { it.label })
        assertTrue(changes.single().differs)
        assertEquals(changes.single().editedValue, changes.single().actualValue)
    }

    @Test
    fun aVisibleChangedAmountShowsBothValues() {
        val changes = changesFor(AppState(), """{"id":"t1","amount":-6400}""", """{"id":"t1","amount":-7200}""")

        assertEquals(listOf("Amount"), changes.map { it.label })
        assertTrue(changes.single().editedValue != changes.single().actualValue)
    }

    private fun hiding(names: Boolean): AppState {
        val state = AppState()
        state.privacyModeEnabled = true
        state.privacyMaskNames = names
        return state
    }

    private fun changesFor(
        state: AppState,
        base: String,
        actual: String,
    ): List<ConflictFieldComparison> {
        var result = emptyList<ConflictFieldComparison>()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                result =
                    actualChangesAgainstDelete(
                        deleteOperation().copy(baseSnapshotJson = base),
                        Json.parseToJsonElement(actual).jsonObject,
                        ConflictFieldNameLookup(),
                        state,
                    )
            }
        }
        return result
    }

    private fun show(
        changes: List<ConflictFieldComparison>,
        actual: JsonObject,
    ) {
        val review =
            ConflictReviewState(
                mutableStateOf("t1"),
                mutableStateOf("revision-2"),
                mutableStateOf(false),
                mutableStateOf(0),
                mutableStateOf(null),
            )
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ConflictVersionChoice(
                    operation = deleteOperation(),
                    record = null,
                    review = review,
                    keptVersion = null,
                    actualVersion = actual,
                    actualDeleted = false,
                    actualChanges = changes,
                    splitLines = null,
                    userEditedFields = emptySet(),
                    keptCategoryName = "Utilities",
                    actualCategoryName = "Unavailable",
                    actualLabel = "Actual",
                    keepThisDeviceEnabled = true,
                    keepActualEnabled = true,
                    state = AppState(),
                )
            }
        }
    }

    private fun deleteOperation() =
        OutboxOperationEntity(
            operationId = "op-delete",
            idempotencyKey = "key-delete",
            budgetId = "budget-1",
            recordType = "transaction",
            recordId = "t1",
            action = "DELETE",
            baseRevision = "revision-1",
            baseSnapshotJson = """{"id":"t1","amount":-6400}""",
            patchJson = "{}",
            optimisticJson = null,
            optimisticRecordDate = null,
            optimisticAccountId = null,
            optimisticCategoryId = null,
            optimisticPayeeId = null,
            optimisticAmountMinor = null,
            optimisticBudgetMonth = null,
            status = "conflict",
            attemptCount = 1,
            serverOperationId = null,
            lastErrorCode = null,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 2L,
        )
}
