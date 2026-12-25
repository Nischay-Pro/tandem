package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.database.DraftPhotoDao
import app.tandemforactual.data.database.DraftPhotoEntity
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.encryptedStorageMissing

/**
 * The draft photo table of the budget's own database when it is an encrypted budget's, otherwise of the main one. An
 * encrypted budget that isn't open has none: its photo waits in memory and is never written anywhere else.
 */
private fun TandemMobileSession.draftPhotos(budgetId: String): DraftPhotoDao? =
    if (encryptedStorageMissing(budgetId)) {
        null
    } else {
        (budgetStorage?.takeIf { it.budgetId == budgetId } ?: mainStorage)?.database?.draftPhotoDao()
    }

/**
 * Keeps the photo of a new transaction that isn't saved yet in this device's database for the budget, which no backup,
 * extension sync or planning record reads. It moves to the planning store only when the transaction is written.
 */
internal suspend fun TandemMobileSession.saveDraftPhoto(
    budgetId: String,
    id: String,
    jpeg: ByteArray,
): Boolean =
    receiptPhotoAction(false) {
        val photos = draftPhotos(budgetId) ?: return@receiptPhotoAction false
        photos.put(DraftPhotoEntity(budgetId, id, nowEpochMillis(), jpeg))
        true
    }

internal suspend fun TandemMobileSession.loadDraftPhoto(
    budgetId: String,
    id: String,
): ByteArray? = receiptPhotoAction<ByteArray?>(null) { draftPhotos(budgetId)?.find(budgetId, id)?.jpeg }

internal suspend fun TandemMobileSession.removeDraftPhoto(
    budgetId: String,
    id: String,
) {
    if (id.isBlank()) return
    receiptPhotoAction(Unit) { draftPhotos(budgetId)?.delete(budgetId, id) }
}

/** Drops every draft photo but the live draft's, such as after the app ended mid-draft or an encrypted budget opened. */
internal suspend fun TandemMobileSession.sweepDraftPhotos(
    budgetId: String,
    draftId: String,
) {
    receiptPhotoAction(Unit) {
        listOfNotNull(mainStorage, budgetStorage).forEach { it.database.draftPhotoDao().deleteExcept(budgetId, draftId) }
    }
}
