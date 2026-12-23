package app.tandemforactual.ui.core.session

import app.tandemforactual.data.actual.CATEGORY_RESTORE_CHANGED
import app.tandemforactual.data.actual.CHANGED_ON_ANOTHER_DEVICE
import app.tandemforactual.data.actual.MOVE_CATEGORY_MISSING
import app.tandemforactual.data.actual.MOVE_OVER_LIMIT
import app.tandemforactual.data.actual.MOVE_SOURCE_SHORT
import app.tandemforactual.data.actual.MOVE_TYPE_MISMATCH
import app.tandemforactual.data.actual.MOVE_UNDER_LIMIT
import app.tandemforactual.data.actual.MovedMoney
import app.tandemforactual.ui.core.INVALID_REQUEST_ERROR_CODE
import app.tandemforactual.ui.core.OPERATION_REJECTED_ERROR_CODE
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.session_move_category_missing
import app.tandemforactual.ui.generated.resources.session_move_over_limit
import app.tandemforactual.ui.generated.resources.session_move_source_short
import app.tandemforactual.ui.generated.resources.session_move_type_mismatch
import app.tandemforactual.ui.generated.resources.session_move_under_limit
import app.tandemforactual.ui.generated.resources.session_mutation_changed_elsewhere
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

class MoveMoneyRefusalsTest {
    private fun payload(json: String) = Json.parseToJsonElement(json).jsonObject

    @Test
    fun anUndoPayloadNamesTheMoveItUndoesAndWhatBothSidesHadBefore() {
        val undo =
            payload(
                """{"month":"2026-12","fromCategoryId":"car","toCategoryId":"household","amountMinor":13600,
                "assignments":[{"categoryId":"household","amountMinor":20000},{"categoryId":"car","amountMinor":-8600}]}""",
            )
        assertEquals(MovedMoney("household", "car", 13_600, 20_000, -8_600), undo.undoneMove())
    }

    @Test
    fun aPlainOrIncompleteMoveIsNotAnUndo() {
        assertNull(payload("""{"fromCategoryId":"a","toCategoryId":"b","amountMinor":1}""").undoneMove())
        assertNull(payload("""{"fromCategoryId":"a","toCategoryId":"b","amountMinor":1,"assignments":[]}""").undoneMove())
        assertNull(payload("""{"toCategoryId":"b","amountMinor":1,"assignments":[]}""").undoneMove())
        assertNull(payload("""{"fromCategoryId":"a","amountMinor":1}""").undoneMove())
        assertNull(payload("""{"fromCategoryId":"a","toCategoryId":"b"}""").undoneMove())
    }

    @Test
    fun undoingAToBudgetMoveRestoresOnlyTheCategoryAndKeepsTheNoteAmount() {
        val undo =
            payload(
                """{"fromCategoryId":"to-budget","toCategoryId":"food","amountMinor":500,"noteAmount":"$5.00",
                "assignments":[{"categoryId":"food","amountMinor":1000}]}""",
            )
        assertEquals(MovedMoney("food", "to-budget", 500, 1_000, 0, "$5.00"), undo.undoneMove())
    }

    @Test
    fun eachMoveRuleExplainsItselfAndCountsAsStoppedOnThisDevice() {
        mapOf(
            MOVE_SOURCE_SHORT to Res.string.session_move_source_short,
            MOVE_CATEGORY_MISSING to Res.string.session_move_category_missing,
            MOVE_TYPE_MISMATCH to Res.string.session_move_type_mismatch,
            MOVE_OVER_LIMIT to Res.string.session_move_over_limit,
            MOVE_UNDER_LIMIT to Res.string.session_move_under_limit,
            CHANGED_ON_ANOTHER_DEVICE to Res.string.session_mutation_changed_elsewhere,
        ).forEach { (code, message) ->
            assertEquals(uiText(message), budgetMutationFailureMessage(code))
            assertEquals(uiText(message), queuedMutationFailureMessage(BudgetReorderKind.MOVE_BUDGET_MONEY, code))
            assertEquals(BudgetMutationFailureDisposition.INPUT_REJECTED, budgetMutationFailureDisposition(code))
            assertTrue(isRefusedOnDevice(code))
        }
        assertTrue(isRefusedOnDevice(INVALID_REQUEST_ERROR_CODE))
        assertTrue(isRefusedOnDevice(CATEGORY_RESTORE_CHANGED))
        assertFalse(isRefusedOnDevice(OPERATION_REJECTED_ERROR_CODE))
        assertFalse(isRefusedOnDevice(null))
    }
}
