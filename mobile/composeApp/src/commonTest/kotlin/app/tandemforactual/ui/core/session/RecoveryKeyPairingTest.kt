package app.tandemforactual.ui.core.session

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class RecoveryKeyPairingTest {
    private val key = ByteArray(32) { (it * 7 + 3).toByte() }

    @Test
    fun aCodeReadsBackToTheSameKeyForItsBudget() {
        val text = recoveryKeyQrText(BUDGET, key)
        val scan = readRecoveryKeyQr(text, BUDGET)
        assertIs<RecoveryKeyScan.Key>(scan)
        assertContentEquals(key, scan.key)
        assertIs<RecoveryKeyScan.Key>(readRecoveryKeyQr("  $text\n", BUDGET))
    }

    @Test
    fun theCodeHoldsAVersionTheBudgetTagAndTheKeyOnly() {
        val text = recoveryKeyQrText(BUDGET, key)
        assertTrue(text.startsWith("tandem-recovery:v1?b="))
        assertFalse(BUDGET in text)
        assertEquals(
            setOf("b", "k"),
            text
                .substringAfter('?')
                .split('&')
                .map { it.substringBefore('=') }
                .toSet(),
        )
        assertTrue(text.length < 100, text)
        assertEquals(16, recoveryKeyBudgetTag(BUDGET).length)
        assertEquals(recoveryKeyBudgetTag(BUDGET), recoveryKeyBudgetTag(BUDGET))
        assertNotEquals(recoveryKeyBudgetTag(BUDGET), recoveryKeyBudgetTag(OTHER_BUDGET))
    }

    @Test
    fun aCodeForAnotherBudgetIsTurnedDown() {
        assertEquals(RecoveryKeyScan.OtherBudget, readRecoveryKeyQr(recoveryKeyQrText(OTHER_BUDGET, key), BUDGET))
        val retagged = recoveryKeyQrText(BUDGET, key).replace(recoveryKeyBudgetTag(BUDGET), "0000000000000000")
        assertEquals(RecoveryKeyScan.OtherBudget, readRecoveryKeyQr(retagged, BUDGET))
    }

    @Test
    fun aNewerFormatAsksForAnUpdate() {
        val newer = recoveryKeyQrText(BUDGET, key).replace(":v1?", ":v2?")
        assertEquals(RecoveryKeyScan.NewerVersion, readRecoveryKeyQr(newer, BUDGET))
        assertEquals(RecoveryKeyScan.NewerVersion, readRecoveryKeyQr("tandem-recovery:v12", BUDGET))
    }

    @Test
    fun anythingElseIsNotARecoveryKey() {
        val text = recoveryKeyQrText(BUDGET, key)
        val tag = recoveryKeyBudgetTag(BUDGET)
        val malformed =
            listOf(
                "",
                "https://example.com",
                formatRecoveryKey(key),
                text.replace(":v1?", ":v0?"),
                text.replace(":v1?", ":vx?"),
                text.replace(":v1?", ":1?"),
                "tandem-recovery:v1",
                "tandem-recovery:v1?b=$tag",
                "tandem-recovery:v1?b=$tag&k=",
                "tandem-recovery:v1?b=$tag&k=not*base64",
                "tandem-recovery:v1?b=$tag&k=AAAA",
                "tandem-recovery:v1?b=&k=${text.substringAfter("&k=")}",
                "tandem-recovery:v1?k=${text.substringAfter("&k=")}",
                "tandem-recovery:v1?b=$tag&kk=${text.substringAfter("&k=")}",
            )
        for (scanned in malformed) {
            assertEquals(RecoveryKeyScan.NotRecoveryKey, readRecoveryKeyQr(scanned, BUDGET), scanned)
        }
    }

    @Test
    fun theSchemeIgnoresCaseAndUnknownFieldsAreSkipped() {
        val text = recoveryKeyQrText(BUDGET, key)
        assertIs<RecoveryKeyScan.Key>(readRecoveryKeyQr(text.replace("tandem-recovery:", "TANDEM-RECOVERY:"), BUDGET))
        assertIs<RecoveryKeyScan.Key>(readRecoveryKeyQr("$text&x=1&flag", BUDGET))
    }

    private companion object {
        const val BUDGET = "6f1c2f3a-1b2c-4d5e-8f90-123456789abc"
        const val OTHER_BUDGET = "0a1b2c3d-4e5f-6071-8293-a4b5c6d7e8f9"
    }
}
