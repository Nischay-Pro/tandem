package app.tandemforactual.ui.feature.budget.components

import app.tandemforactual.ui.core.state.LiveCategorySummary
import app.tandemforactual.ui.core.state.MoveMoneyRequest
import kotlin.test.Test
import kotlin.test.assertEquals

class MoveMoneyPresetTest {
    private fun category(
        id: String,
        balance: Long,
    ) = LiveCategorySummary(id, id, 0, 0, balance)

    private val car = category("car", -13_600)
    private val categories = listOf(category("food", 4_000), car, category("fun", 22_000), category("gifts", -500))

    @Test
    fun coveringOverspendingDrawsOnTheCategoryWithTheMostLeft() {
        assertEquals(MoveMoneyPreset("fun", "car", 13_600), moveMoneyPreset(MoveMoneyRequest(13_600), car, categories))
    }

    @Test
    fun coveringOverspendingDoesNotPresetMoreThanTheSourceHas() {
        assertEquals(MoveMoneyPreset("fun", "car", 22_000), moveMoneyPreset(MoveMoneyRequest(30_000), car, categories))
    }

    @Test
    fun coveringWithNothingLeftAnywhereLeavesTheSourceToChoose() {
        assertEquals(MoveMoneyPreset("", "car", 13_600), moveMoneyPreset(MoveMoneyRequest(13_600), car, listOf(car)))
    }

    @Test
    fun aPlainMoveFromAnOverspentCategoryCoversIt() {
        assertEquals(MoveMoneyPreset("fun", "car", 13_600), moveMoneyPreset(MoveMoneyRequest(0), car, categories))
    }

    @Test
    fun aPlainMoveSendsMoneyToTheMostOverspentCategory() {
        val food = categories[0]
        assertEquals(MoveMoneyPreset("food", "car", 4_000), moveMoneyDefaults(food, categories))
        assertEquals(MoveMoneyPreset("fun", "car", 13_600), moveMoneyDefaults(categories[2], categories))
        assertEquals(MoveMoneyPreset("food", "", null), moveMoneyDefaults(food, listOf(food, categories[2])))
        assertEquals(MoveMoneyPreset("empty", "car", null), moveMoneyDefaults(category("empty", 0), categories))
    }

    @Test
    fun aShortcutNamesTheCategoriesAndAmount() {
        val leisure = categories[2]
        assertEquals(MoveMoneyPreset("fun", "car", 500), moveMoneyPreset(MoveMoneyRequest(0, "fun", "car", 500), leisure, categories))
        assertEquals(MoveMoneyPreset("food", "car", null), moveMoneyPreset(MoveMoneyRequest(0, toId = "car"), car, categories))
        assertEquals(MoveMoneyPreset("car", "food", null), moveMoneyPreset(MoveMoneyRequest(0, "zzz", amountMinor = 0), car, categories))
        assertEquals(MoveMoneyPreset("food", "car", null), moveMoneyPreset(MoveMoneyRequest(0, "car", "car"), car, categories))
    }
}
