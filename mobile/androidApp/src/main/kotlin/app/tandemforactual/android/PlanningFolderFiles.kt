package app.tandemforactual.android

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import app.tandemforactual.data.planning.DeviceFolderFiles
import app.tandemforactual.data.planning.PlanningFolderProblem

/**
 * The folder picked for planning sync, reached through the storage framework with the permission kept at picking time.
 * Cloud apps that offer a folder there fetch a file when it's opened, so every listed file counts as downloaded.
 */
internal class PlanningFolderFiles(
    context: Context,
    private val tree: Uri,
) : DeviceFolderFiles {
    private val resolver = context.contentResolver
    private val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    private val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

    override fun problem(): PlanningFolderProblem? {
        val granted = resolver.persistedUriPermissions.any { it.uri == tree && it.isReadPermission && it.isWritePermission }
        return if (granted) folderProblem() else PlanningFolderProblem.ACCESS_LOST
    }

    private fun folderProblem(): PlanningFolderProblem? =
        try {
            val found =
                resolver
                    .query(parent, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)
                    ?.use { it.moveToFirst() }
            if (found == true) null else PlanningFolderProblem.MISSING
        } catch (_: SecurityException) {
            PlanningFolderProblem.ACCESS_LOST
        } catch (_: Exception) {
            PlanningFolderProblem.MISSING
        }

    override fun names(): List<String> = entries().keys.toList()

    override fun downloaded(name: String) = true

    override fun startDownload(name: String) = Unit

    override fun read(name: String): ByteArray? =
        entries()[name]?.let { document -> resolver.openInputStream(document)?.use { stream -> stream.readBytes() } }

    override fun write(
        name: String,
        bytes: ByteArray,
    ) {
        val document = entries()[name] ?: checkNotNull(DocumentsContract.createDocument(resolver, parent, "application/octet-stream", name))
        checkNotNull(resolver.openOutputStream(document, "wt")).use { it.write(bytes) }
    }

    override fun delete(name: String) {
        entries()[name]?.let { DocumentsContract.deleteDocument(resolver, it) }
    }

    private fun entries(): Map<String, Uri> =
        resolver
            .query(
                children,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                null,
                null,
                null,
            )?.use { cursor ->
                buildMap {
                    while (cursor.moveToNext()) {
                        put(cursor.getString(0), DocumentsContract.buildDocumentUriUsingTree(parent, cursor.getString(1)))
                    }
                }
            }.orEmpty()
}
