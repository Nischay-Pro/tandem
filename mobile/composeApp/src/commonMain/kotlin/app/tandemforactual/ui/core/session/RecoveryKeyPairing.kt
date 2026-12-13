package app.tandemforactual.ui.core.session

import app.tandemforactual.data.planning.PlanningKeys
import app.tandemforactual.ui.core.KEY_BYTES
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

private const val SCHEME = "tandem-recovery:"
private const val VERSION = 1
private const val BUDGET_TAG_BYTES = 8
private val budgetTagInfo = "tandem-recovery-qr/budget/v1".encodeToByteArray()

/** What a scanned QR code holds for this budget. */
internal sealed interface RecoveryKeyScan {
    class Key(
        val key: ByteArray,
    ) : RecoveryKeyScan

    /** A Tandem recovery key, but for another budget or server. */
    data object OtherBudget : RecoveryKeyScan

    /** A Tandem recovery key in a format a newer version of Tandem writes. */
    data object NewerVersion : RecoveryKeyScan

    /** Anything else, such as another app's QR code or a damaged one. */
    data object NotRecoveryKey : RecoveryKeyScan
}

/** A short tag that tells budgets apart without naming them; the QR code carries it instead of the budget's id. */
internal fun recoveryKeyBudgetTag(budgetId: String): String =
    PlanningKeys
        .hkdf(budgetId.encodeToByteArray(), ByteArray(0), budgetTagInfo, BUDGET_TAG_BYTES)
        .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

/** The QR code text that hands [key] to a new device: a version, the budget's tag and the key, nothing else. */
@OptIn(ExperimentalEncodingApi::class)
internal fun recoveryKeyQrText(
    budgetId: String,
    key: ByteArray,
): String = "${SCHEME}v$VERSION?b=${recoveryKeyBudgetTag(budgetId)}&k=${Base64.UrlSafe.encode(key)}"

/** Reads a scanned QR code, keeping the key only when it's a Tandem recovery key for [budgetId]. */
@OptIn(ExperimentalEncodingApi::class)
internal fun readRecoveryKeyQr(
    text: String,
    budgetId: String,
): RecoveryKeyScan {
    val trimmed = text.trim()
    if (!trimmed.startsWith(SCHEME, ignoreCase = true)) return RecoveryKeyScan.NotRecoveryKey
    val body = trimmed.substring(SCHEME.length)
    val version =
        body
            .substringBefore('?')
            .takeIf { it.startsWith('v') }
            ?.drop(1)
            ?.toIntOrNull()
    val fields =
        body
            .substringAfter('?', "")
            .split('&')
            .filter { '=' in it }
            .associate { it.substringBefore('=') to it.substringAfter('=') }
    val key = fields["k"]?.let { runCatching { Base64.UrlSafe.decode(it) }.getOrNull() }?.takeIf { it.size == KEY_BYTES }
    return when {
        version == null || version < VERSION -> RecoveryKeyScan.NotRecoveryKey
        version > VERSION -> RecoveryKeyScan.NewerVersion
        key == null || fields["b"].isNullOrEmpty() -> RecoveryKeyScan.NotRecoveryKey
        fields["b"] != recoveryKeyBudgetTag(budgetId) -> RecoveryKeyScan.OtherBudget
        else -> RecoveryKeyScan.Key(key)
    }
}
