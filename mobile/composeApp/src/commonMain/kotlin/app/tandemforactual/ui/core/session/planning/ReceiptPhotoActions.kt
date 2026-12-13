package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.planning.ReceiptPhotoSettings
import app.tandemforactual.data.planning.ReceiptPhotoUsage
import app.tandemforactual.data.planning.ReceiptPhotos
import app.tandemforactual.data.planning.adoptActualIds
import app.tandemforactual.data.planning.deleteAll
import app.tandemforactual.data.planning.keyFor
import app.tandemforactual.data.planning.removeAddedBefore
import app.tandemforactual.data.planning.removeOldestBeyond
import app.tandemforactual.data.planning.removeOrphans
import app.tandemforactual.data.store.actualTransactionIds
import app.tandemforactual.data.store.countVisibleRecords
import app.tandemforactual.data.store.isLocked
import app.tandemforactual.data.store.knownTransactionKeys
import app.tandemforactual.ui.core.BYTES_PER_MEGABYTE
import app.tandemforactual.ui.core.MILLIS_PER_DAY
import app.tandemforactual.ui.core.session.SessionHost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext

/** How long a photo added with a Tandem id waits for its transaction to reach Actual before it counts as left behind. */
internal const val RECEIPT_PHOTO_GRACE_MILLIS = 14 * MILLIS_PER_DAY

private const val TANDEM_ID_PREFIX = "tandem:"

/** An average month, for keeping photos a number of months. */
private const val MONTH_MILLIS = 2_629_800_000L

/** The keys a transaction's photo can be kept under: its id, then the Tandem id it was added with, which Actual keeps. */
internal fun receiptPhotoKeys(
    transactionId: String,
    importedId: String?,
): List<String> =
    listOfNotNull(
        transactionId.takeIf(String::isNotBlank),
        importedId?.takeIf { it.startsWith(TANDEM_ID_PREFIX) && it != transactionId },
    )

internal fun SessionHost.receiptPhotos(budgetId: String): ReceiptPhotos? =
    budgetId.takeIf(String::isNotBlank)?.let(planning::planningStore)?.let { ReceiptPhotos(it, nowEpochMillis) }

/** Each photo's version by transaction key, so a screen shows a photo again when it is added, replaced or removed. */
internal fun SessionHost.receiptPhotoVersions(budgetId: String): Flow<Map<String, String>> =
    receiptPhotos(budgetId)?.attached() ?: emptyFlow()

/** The budget's receipt photo settings, off until turned on. */
internal fun SessionHost.receiptPhotoSettings(budgetId: String): Flow<ReceiptPhotoSettings> =
    receiptPhotos(budgetId)?.settings() ?: flowOf(ReceiptPhotoSettings())

/** How many photos the budget keeps and the space they take. */
internal fun SessionHost.receiptPhotoUsage(budgetId: String): Flow<ReceiptPhotoUsage> =
    receiptPhotos(budgetId)?.usage() ?: flowOf(ReceiptPhotoUsage(0, 0))

/** Saves the settings and, when they set a shorter time to keep photos, removes the photos past it straight away. */
internal suspend fun SessionHost.saveReceiptPhotoSettings(
    budgetId: String,
    settings: ReceiptPhotoSettings,
): Boolean {
    if (refuseWriteInReadOnlyMode()) return false
    return receiptPhotoAction(false) {
        val photos = receiptPhotos(budgetId) ?: return@receiptPhotoAction false
        photos.save(settings)
        removeExpired(photos, settings)
        true
    }
}

/** Removes every receipt photo in the budget; the transactions stay as they are. Returns how many were removed. */
internal suspend fun SessionHost.deleteAllReceiptPhotos(budgetId: String): Int? {
    if (refuseWriteInReadOnlyMode()) return null
    return receiptPhotoAction(null) { receiptPhotos(budgetId)?.deleteAll() }
}

/** Photos removed automatically: past the time the settings keep them, and the oldest beyond the storage limit. */
internal data class ReceiptPhotoRemoval(
    val byAge: Int,
    val bySize: Int,
) {
    val total get() = byAge + bySize
}

/** Removes photos past the time [settings] keep them, then the oldest beyond the storage limit. */
internal suspend fun ReceiptPhotos.removePast(
    settings: ReceiptPhotoSettings,
    now: Long,
): ReceiptPhotoRemoval =
    ReceiptPhotoRemoval(
        byAge = if (settings.keepMonths > 0) removeAddedBefore(now - settings.keepMonths * MONTH_MILLIS) else 0,
        bySize = if (settings.limitMegabytes > 0) removeOldestBeyond(settings.limitMegabytes * BYTES_PER_MEGABYTE) else 0,
    )

private suspend fun SessionHost.removeExpired(
    photos: ReceiptPhotos,
    settings: ReceiptPhotoSettings,
): ReceiptPhotoRemoval = photos.removePast(settings, nowEpochMillis())

/** The photo kept with the transaction known by [keys], or null when it has none or it can't be read. */
internal suspend fun SessionHost.loadReceiptPhoto(
    budgetId: String,
    keys: List<String>,
): ByteArray? =
    receiptPhotoAction(null) {
        val photos = receiptPhotos(budgetId) ?: return@receiptPhotoAction null
        photos.keyFor(keys)?.let { photos.load(it) }
    }

/** Keeps [jpeg] with the transaction known by [keys], in place of any photo it had. Returns whether it was saved. */
internal suspend fun SessionHost.saveReceiptPhoto(
    budgetId: String,
    keys: List<String>,
    jpeg: ByteArray,
): Boolean {
    if (keys.isEmpty() || refuseWriteInReadOnlyMode()) return false
    return receiptPhotoAction(false) {
        val photos = receiptPhotos(budgetId) ?: return@receiptPhotoAction false
        photos.save(photos.keyFor(keys) ?: keys.first(), jpeg)
        removeExpired(photos, photos.settings().first())
        true
    }
}

/** Removes the photo kept with the transaction known by [keys]. Returns whether it was removed. */
internal suspend fun SessionHost.removeReceiptPhoto(
    budgetId: String,
    keys: List<String>,
): Boolean {
    if (refuseWriteInReadOnlyMode()) return false
    return receiptPhotoAction(false) {
        val photos = receiptPhotos(budgetId) ?: return@receiptPhotoAction false
        keys.forEach { photos.delete(it) }
        true
    }
}

/**
 * Removes photos past the time or storage the budget keeps them for, and photos whose transaction was deleted here or on another
 * device. The second waits until the budget holds transactions, so a budget that hasn't downloaded never loses photos.
 * Photos added with a Tandem id move to their transaction's Actual id once it has one. Nothing changes while the
 * budget is read-only. Returns what was removed for being too old or over the limit.
 */
internal suspend fun SessionHost.tidyReceiptPhotos(
    budgetId: String,
    readOnly: Boolean,
): ReceiptPhotoRemoval {
    val none = ReceiptPhotoRemoval(0, 0)
    val repository = repository ?: return none
    if (readOnly || writeLock.isLocked()) return none
    return receiptPhotoAction(none) {
        val photos = receiptPhotos(budgetId) ?: return@receiptPhotoAction none
        val expired = removeExpired(photos, photos.settings().first())
        if (repository.countVisibleRecords(budgetId, "transaction") == 0L) return@receiptPhotoAction expired
        photos.adoptActualIds { repository.actualTransactionIds(budgetId, it) }
        photos.removeOrphans(RECEIPT_PHOTO_GRACE_MILLIS) { repository.knownTransactionKeys(budgetId, it) }
        expired
    }
}

private suspend fun <T> receiptPhotoAction(
    failed: T,
    action: suspend () -> T,
): T =
    try {
        withContext(Dispatchers.Default) { action() }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        failed
    }
