package app.tandemforactual.ui.core.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BiometricBudgetsTest {
    @Test
    fun eachBudgetKeepsItsOwnChoiceApartFromTheAppLock() {
        val state = AppState().apply { chooseBiometrics("b1", on = true) }
        state.chooseBiometrics("b2", on = true)
        state.chooseBiometrics("b1", on = false)

        val restored = AppState().apply { restorePersistentSettings(state.persistentSettings()) }

        assertEquals(setOf("b2"), restored.biometricBudgetIds)
        assertEquals(false, restored.biometricLockEnabled)
    }

    @Test
    fun whoeverHadTheOneSwitchOnKeepsBoth() {
        val old = mapOf("biometricLockEnabled" to "true", "selectedBudgetEncrypted" to "true", "selectedBudgetId" to "b1")
        val restored = AppState().apply { restorePersistentSettings(old) }
        assertTrue(restored.biometricLockEnabled)
        assertEquals(setOf("b1"), restored.biometricBudgetIds)

        assertEquals(emptySet(), restoredBiometricBudgets(old + ("selectedBudgetEncrypted" to "false")))
        assertEquals(emptySet(), restoredBiometricBudgets(old + ("biometricLockEnabled" to "false")))
        assertEquals(emptySet(), restoredBiometricBudgets(old + ("biometricBudgetIds" to "")), "a saved choice always wins")
    }
}
