package app.tandemforactual.ui.core.ui

import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.ui.core.session.recoveryKeyQrText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.recovery_key_scan_not_key
import app.tandemforactual.ui.generated.resources.recovery_key_scan_other_budget
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RecoveryKeyScannerTest {
    private val taken = mutableListOf<ByteArray>()
    private val scanner = RecoveryKeyScanner("budget-1") { taken += it }

    @Test
    fun keepsNoCodeTextAndTakesTheKeyOnce() {
        val key = PlanningCipher.newKey()
        scanner.read("not a key")
        assertEquals(Res.string.recovery_key_scan_not_key, scanner.problem)
        scanner.read(recoveryKeyQrText("budget-2", key))
        assertEquals(Res.string.recovery_key_scan_other_budget, scanner.problem)

        scanner.read(recoveryKeyQrText("budget-1", key))
        scanner.read(recoveryKeyQrText("budget-1", key))
        scanner.read("not a key")
        assertEquals(1, taken.size)
        assertContentEquals(key, taken.single())
        assertNull(scanner.problem)
        assertEquals(
            emptyList<String>(),
            RecoveryKeyScanner::class.java.declaredFields
                .filter { it.type == String::class.java && it.name != "budgetId" }
                .map { it.name },
        )
    }
}
