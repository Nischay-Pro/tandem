package app.tandemforactual.ui.core.format

import app.tandemforactual.ui.core.MAX_SHARED_TEXT
import app.tandemforactual.ui.core.MILLIS_PER_SECOND
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** What an on-device language model read from a shared message; every part is text as the model gave it. */
data class OnDeviceReading(
    val amount: String?,
    val isIncome: Boolean,
    val payee: String?,
    val date: String?,
)

/** A model on this device that reads payment messages without sending them anywhere, such as Apple's on iOS 26. */
interface OnDeviceTransactionReader {
    /** Answers once with what the model read, or null when it can't run or found no payment. */
    fun read(
        text: String,
        completion: (OnDeviceReading?) -> Unit,
    )
}

/** The platform's reader, installed at launch where the device has one. */
object OnDeviceText {
    var reader: OnDeviceTransactionReader? = null
}

/**
 * Reads shared text: the user's and built-in message formats first, then the on-device model when there is one, then
 * the shape-based fallback. The model's amount counts only when its digits appear in the message itself.
 */
internal suspend fun readSharedTransactionText(
    text: String,
    formats: List<PaymentTextFormat>,
    reader: OnDeviceTransactionReader? = OnDeviceText.reader,
): SharedTransactionText? {
    val trimmed = text.trim().take(MAX_SHARED_TEXT)
    if (trimmed.isEmpty()) return null
    if (reader == null || readPaymentText(trimmed, formats) != null) return parseSharedTransactionText(trimmed, formats)
    val reading = withTimeoutOrNull(MODEL_TIMEOUT_MS) { suspendCancellableCoroutine { done -> reader.read(trimmed) { done.resume(it) } } }
    return reading?.let { trustedReading(it, trimmed) } ?: parseSharedTransactionText(trimmed, formats)
}

internal fun trustedReading(
    reading: OnDeviceReading,
    original: String,
): SharedTransactionText? {
    val amountText = reading.amount?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val digits = amountText.filter(Char::isDigit).trimStart('0')
    val textDigits = original.filter(Char::isDigit)
    if (digits.isEmpty() || digits !in textDigits) return null
    val amountMinor = sharedAmountHundredths(amountText.filter { it.isDigit() || it in ".,'’ " }.trim()) ?: return null
    return SharedTransactionText(
        amountMinor = amountMinor,
        isIncome = reading.isIncome,
        payeeHint =
            reading.payee
                ?.trim()
                ?.takeIf { it.any(Char::isLetter) }
                ?.take(MAX_PAYEE),
        original = original,
        dateText = reading.date?.trim()?.takeIf { it.isNotEmpty() },
    )
}

private const val MODEL_TIMEOUT_MS = 8 * MILLIS_PER_SECOND
private const val MAX_PAYEE = 100
