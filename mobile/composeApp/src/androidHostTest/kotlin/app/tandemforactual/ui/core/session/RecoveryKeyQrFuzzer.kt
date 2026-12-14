package app.tandemforactual.ui.core.session

import app.tandemforactual.data.planning.PlanningCipher

/** Reads text as a scanned QR code, and checks that a recovery key QR code made from the same bytes reads back. */
object RecoveryKeyQrFuzzer {
    @JvmStatic
    fun fuzzerTestOneInput(data: ByteArray) {
        val scan = readRecoveryKeyQr(data.decodeToString(), "budget")
        if (scan is RecoveryKeyScan.Key) check(scan.key.size == PlanningCipher.KEY_BYTES) { "Read a ${scan.key.size}-byte key" }
        if (data.size < PlanningCipher.KEY_BYTES) return
        val key = data.copyOf(PlanningCipher.KEY_BYTES)
        val budgetId = data.copyOfRange(PlanningCipher.KEY_BYTES, data.size).decodeToString()
        val read = readRecoveryKeyQr(recoveryKeyQrText(budgetId, key), budgetId)
        check(read is RecoveryKeyScan.Key && read.key.contentEquals(key)) { "A recovery key QR code didn't read back" }
    }
}
