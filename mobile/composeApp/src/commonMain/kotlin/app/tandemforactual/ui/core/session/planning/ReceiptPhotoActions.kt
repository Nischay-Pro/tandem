package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.actual.isTandemId
import app.tandemforactual.data.planning.ReceiptPhotoSettings
import app.tandemforactual.data.planning.ReceiptPhotos
import app.tandemforactual.data.planning.keyFor
import app.tandemforactual.ui.core.session.SessionHost
import app.tandemforactual.ui.core.session.receiptPhotoRemovalAllowed
import app.tandemforactual.ui.core.session.recoverExpected
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** The keys a transaction's photo can be kept under: its id, then the one an earlier version of Tandem added it with. */
internal fun receiptPhotoKeys(
    transactionId: String,
    importedId: String?,
): List<String> =
    listOfNotNull(
        transactionId.takeIf(String::isNotBlank),
        importedId?.takeIf { isTandemId(it) && it != transactionId },
    )

internal fun SessionHost.receiptPhotos(budgetId: String): ReceiptPhotos? =
    budgetId.takeIf(String::isNotBlank)?.let(planning::planningStore)?.let { ReceiptPhotos(it, nowEpochMillis) }

/** Each photo's version by transaction key, so a screen shows a photo again when it is added, replaced or removed. */
internal fun SessionHost.receiptPhotoVersions(budgetId: String): Flow<Map<String, String>> =
    receiptPhotos(budgetId)?.attached() ?: emptyFlow()

internal suspend fun SessionHost.removeExpired(
    budgetId: String,
    photos: ReceiptPhotos,
    settings: ReceiptPhotoSettings,
): ReceiptPhotoRemoval = photos.removePast(settings, nowEpochMillis(), preferencesStore?.receiptPhotoRemovalAllowed(budgetId) == true)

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
        removeExpired(budgetId, photos, photos.settings().first())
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

internal suspend fun <T> receiptPhotoAction(
    failed: T,
    action: suspend () -> T,
): T = recoverExpected({ withContext(Dispatchers.Default) { action() } }) { failed }
