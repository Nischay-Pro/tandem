package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.planning.ReceiptPhotos
import app.tandemforactual.data.store.countVisibleRecords
import app.tandemforactual.data.store.knownTransactionKeys
import app.tandemforactual.ui.core.session.SessionHost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.withContext

/** How long a photo added with a Tandem id waits for its transaction to reach Actual before it counts as left behind. */
internal const val RECEIPT_PHOTO_GRACE_MILLIS = 14L * 24 * 60 * 60 * 1000

private const val TANDEM_ID_PREFIX = "tandem:"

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
 * Removes photos whose transaction was deleted, here or on another device. Skipped until the budget holds transactions,
 * so a budget that hasn't downloaded yet never loses its photos.
 */
internal suspend fun SessionHost.removeOrphanReceiptPhotos(budgetId: String) {
    val repository = repository ?: return
    receiptPhotoAction(Unit) {
        if (repository.countVisibleRecords(budgetId, "transaction") == 0L) return@receiptPhotoAction
        receiptPhotos(budgetId)?.removeOrphans(RECEIPT_PHOTO_GRACE_MILLIS) { repository.knownTransactionKeys(budgetId, it) }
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
