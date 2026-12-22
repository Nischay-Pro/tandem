package app.tandemforactual.ui.core.automation

import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.inbox.InboxFile
import app.tandemforactual.data.json.longOrNull
import app.tandemforactual.data.planning.PlanningCipher
import app.tandemforactual.data.planning.PlanningStore
import app.tandemforactual.data.planning.paymentFormats
import app.tandemforactual.data.store.AppPreferencesStore
import app.tandemforactual.data.store.LocalBudgetRepository
import app.tandemforactual.data.store.PreferenceWriteLock
import app.tandemforactual.data.store.ReadingOnly
import app.tandemforactual.data.store.findRecords
import app.tandemforactual.ui.core.ACCOUNT_RECORD
import app.tandemforactual.ui.core.CLOSED_FIELD
import app.tandemforactual.ui.core.HUNDREDTHS_PER_UNIT
import app.tandemforactual.ui.core.MILLIS_PER_DAY
import app.tandemforactual.ui.core.MILLIS_PER_MINUTE
import app.tandemforactual.ui.core.format.BUILT_IN_PAYMENT_FORMATS
import app.tandemforactual.ui.core.format.PaymentTextFormat
import app.tandemforactual.ui.core.format.SharedTransactionText
import app.tandemforactual.ui.core.format.customPaymentFormats
import app.tandemforactual.ui.core.format.matchAccountByDigits
import app.tandemforactual.ui.core.format.parseSharedTransactionText
import app.tandemforactual.ui.core.format.readPaymentText
import app.tandemforactual.ui.core.session.DeviceCredentialStore
import app.tandemforactual.ui.core.session.PlanningKeyring
import app.tandemforactual.ui.core.state.booleanValue
import app.tandemforactual.ui.core.state.recordBody
import app.tandemforactual.ui.core.state.recordName
import app.tandemforactual.ui.core.watch.watchAccount
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/** Reading payment notifications from apps the user picked; off until turned on in Settings → Automation. */
object NotificationCapture {
    const val ENABLED = "notificationCaptureEnabled"
    const val APPS = "notificationCaptureApps"
    const val SEEN = "internal:notification-capture-seen"
    const val SOURCE = "Notification"

    fun enabled(preferences: Map<String, String>): Boolean = preferences[ENABLED]?.toBooleanStrictOrNull() == true

    fun decodeApps(text: String?): Set<String> =
        text
            .orEmpty()
            .split(',')
            .map(String::trim)
            .filter(String::isNotEmpty)
            .toSet()

    fun encodeApps(apps: Set<String>): String = apps.sorted().joinToString(",")

    /** Whether a notification from [packageName] may be read: capture is on and the user picked that app. */
    fun allows(
        preferences: Map<String, String>,
        packageName: String,
    ): Boolean = enabled(preferences) && packageName.isNotBlank() && packageName in decodeApps(preferences[APPS])
}

private val PAYMENT_WORDS =
    Regex(
        """\b(debited|credited|spent|paid|sent|received|charged|purchase|withdrawn|transaction|payment|refund|card|upi)\b|••""",
        RegexOption.IGNORE_CASE,
    )

/**
 * The payment in a notification, read with the same formats as shared text; null unless it has an amount and either
 * a known format or wording that names a payment, so offers and reminders with a price are left alone.
 */
internal fun notificationPayment(
    text: String,
    formats: List<PaymentTextFormat>,
): SharedTransactionText? {
    val read = parseSharedTransactionText(text, formats) ?: return null
    if ((read.amountMinor ?: 0L) <= 0L) return null
    if (readPaymentText(read.original, formats) == null && !PAYMENT_WORDS.containsMatchIn(read.original)) return null
    return read
}

/**
 * What identifies one payment across the notifications a bank and a payment app post for it: its reference when there
 * is one, and always its amount and direction.
 */
internal fun paymentKeys(payment: SharedTransactionText): List<String> =
    listOfNotNull(
        payment.reference?.let { "ref:$it" },
        "pay:${payment.amountMinor}:${if (payment.isIncome) "in" else "out"}",
    )

/** Payments already queued, by key, with when; a key without a reference counts only for a few minutes. */
internal class CapturedKeys(
    val seen: Map<String, Long>,
) {
    fun repeats(
        keys: List<String>,
        nowEpochMs: Long,
    ): Boolean = keys.any { key -> seen[key]?.let { nowEpochMs - it in 0 until windowOf(key) } == true }

    fun plus(
        keys: List<String>,
        nowEpochMs: Long,
    ): CapturedKeys =
        CapturedKeys(
            (seen.filter { (key, at) -> nowEpochMs - at in 0 until windowOf(key) } + keys.associateWith { nowEpochMs })
                .entries
                .sortedByDescending { it.value }
                .take(MAX_KEPT)
                .associate { it.key to it.value },
        )

    fun encode(): String = buildJsonObject { seen.forEach { (key, at) -> put(key, JsonPrimitive(at)) } }.toString()

    companion object {
        fun decode(text: String?): CapturedKeys {
            val root = text?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() }
            return CapturedKeys(root?.mapNotNull { (key, at) -> (at as? JsonPrimitive)?.longOrNull?.let { key to it } }?.toMap().orEmpty())
        }
    }
}

private fun windowOf(key: String): Long = if (key.startsWith("ref:")) REFERENCE_WINDOW_MS else AMOUNT_WINDOW_MS

/** What to add for [payment]: money in or out as plain text, the account its last digits name, and its reference. */
internal fun notificationPaymentInput(
    payment: SharedTransactionText,
    accounts: List<Pair<String, String>>,
): AutomationTransactionInput {
    val amount = payment.amountMinor ?: 0L
    val plain = "${amount / HUNDREDTHS_PER_UNIT}.${(amount % HUNDREDTHS_PER_UNIT).toString().padStart(2, '0')}"
    return AutomationTransactionInput(
        amount = if (payment.isIncome) "+$plain" else "-$plain",
        payee = payment.payeeHint,
        account = matchAccountByDigits(payment.accountDigits, accounts)?.first,
        externalId = payment.reference?.let { "notification:$it" },
        amountFormat = AutomationAmountFormat.PLAIN,
    )
}

/** A queued payment and the keys that spot it again in a later notification. */
class CapturedPayment internal constructor(
    val added: AutomatedTransaction,
    internal val keys: List<String>,
)

/**
 * Reads [text] and holds the payment under To approve in the open budget [database]; null when it isn't a payment or
 * was already queued. Custom formats are read with the planning key kept in [planningKeys].
 */
suspend fun captureNotificationPayment(
    database: TandemDatabase,
    mainDatabase: TandemDatabase,
    planningKeys: DeviceCredentialStore?,
    budgetId: String,
    text: String,
    todayIso: String,
    nowEpochMs: Long,
): CapturedPayment? {
    val preferences = AppPreferencesStore(mainDatabase).read()
    val formats = customFormats(database, planningKeys, budgetId) + BUILT_IN_PAYMENT_FORMATS
    val payment = notificationPayment(text, formats) ?: return null
    val keys = paymentKeys(payment)
    if (CapturedKeys.decode(preferences[NotificationCapture.SEEN]).repeats(keys, nowEpochMs)) return null
    val repository = LocalBudgetRepository(database, writeLock = ReadingOnly) { nowEpochMs }
    val accounts =
        repository
            .findRecords(budgetId, ACCOUNT_RECORD)
            .filterNot { it.recordBody()?.booleanValue(CLOSED_FIELD) == true }
            .mapNotNull { account -> account.recordName()?.let { account.recordId to it } }
    val input = notificationPaymentInput(payment, accounts)
    val filled = if (input.account == null) input.copy(account = watchAccount(repository, budgetId, preferences)?.first) else input
    val added =
        addAutomatedTransaction(
            database,
            budgetId,
            filled,
            NotificationCapture.SOURCE,
            todayIso,
            nowEpochMs,
            reviewFirst = true,
            writeLock = PreferenceWriteLock(mainDatabase),
        )
    return CapturedPayment(added, keys).takeUnless { added.repeated }
}

/**
 * Seals the payment in [text] for a locked encrypted budget, read with the built-in formats only; it's added and held
 * under To approve at the next unlock, in the account set for new transactions.
 */
suspend fun sealNotificationPayment(
    mainDatabase: TandemDatabase,
    inbox: InboxFile,
    budgetId: String,
    text: String,
    todayIso: String,
    nowEpochMs: Long,
): CapturedPayment? {
    val preferences = AppPreferencesStore(mainDatabase).read()
    val payment = notificationPayment(text, BUILT_IN_PAYMENT_FORMATS) ?: return null
    val keys = paymentKeys(payment)
    if (CapturedKeys.decode(preferences[NotificationCapture.SEEN]).repeats(keys, nowEpochMs)) return null
    val input = notificationPaymentInput(payment, emptyList())
    val sealed =
        sealAutomatedTransaction(
            mainDatabase,
            inbox,
            budgetId,
            input,
            NotificationCapture.SOURCE,
            todayIso,
            nowEpochMs,
            accountRequired = false,
            holdForReview = true,
        )
    return CapturedPayment(sealed, keys)
}

/** Remembers [captured], so the next notifications about the same payment are skipped. */
suspend fun rememberCapturedPayment(
    mainDatabase: TandemDatabase,
    captured: CapturedPayment,
    nowEpochMs: Long,
) {
    val store = AppPreferencesStore(mainDatabase)
    val seen = CapturedKeys.decode(store.read()[NotificationCapture.SEEN])
    store.putValue(NotificationCapture.SEEN, seen.plus(captured.keys, nowEpochMs).encode())
}

private suspend fun customFormats(
    database: TandemDatabase,
    planningKeys: DeviceCredentialStore?,
    budgetId: String,
): List<PaymentTextFormat> {
    val key = planningKeys?.let { PlanningKeyring(it).existingKey(budgetId) } ?: return emptyList()
    return try {
        customPaymentFormats(
            PlanningStore(database.planningRecordDao(), budgetId, PlanningCipher(key), writeLock = ReadingOnly) { 0L }
                .paymentFormats()
                .first(),
        )
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        emptyList()
    }
}

private const val AMOUNT_WINDOW_MS = 15 * MILLIS_PER_MINUTE
private const val REFERENCE_WINDOW_MS = 3 * MILLIS_PER_DAY
private const val MAX_KEPT = 200
