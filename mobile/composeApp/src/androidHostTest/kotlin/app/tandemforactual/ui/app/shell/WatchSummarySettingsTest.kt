package app.tandemforactual.ui.app.shell

import app.tandemforactual.ui.core.state.AppState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class WatchSummarySettingsTest {
    private val state = AppState().apply { privacyModeEnabled = true }

    @Test
    fun switchingHideNamesTooOnAndOffChangesTheKeyEvenWhileAmountsAreAlreadyHidden() {
        val before = state.watchSummarySettings()

        state.privacyMaskNames = true
        val on = state.watchSummarySettings()
        state.privacyMaskNames = false

        assertNotEquals(before, on)
        assertEquals(before, state.watchSummarySettings())
    }

    @Test
    fun everySettingThatChangesWhatTheWatchShowsChangesTheKey() {
        val changes: List<AppState.() -> Unit> =
            listOf(
                { selectedBudgetId = "budget-2" },
                { selectedBudget = "Household" },
                { privacyModeEnabled = false },
                { readOnlyMode = true },
                { biometricLockEnabled = true },
                { lastTransactionAccountId = "savings" },
                { pinnedCategoryIds = "budget-1:groceries" },
                { monthStartDay = 25 },
            )

        changes.forEach { change ->
            val fresh = AppState().apply { privacyModeEnabled = true }
            val before = fresh.watchSummarySettings()
            fresh.change()
            assertNotEquals(before, fresh.watchSummarySettings())
        }
    }
}
