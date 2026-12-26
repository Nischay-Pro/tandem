package app.tandemforactual.android

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import app.tandemforactual.data.planning.DeviceFolderFiles
import app.tandemforactual.data.planning.PlanningFolderException
import app.tandemforactual.data.planning.PlanningFolderProblem
import java.io.FileNotFoundException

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

    override fun names(): List<String> = guard { entries().keys.toList() }

    override fun downloaded(name: String) = true

    override fun startDownload(name: String) = Unit

    override fun read(name: String): ByteArray? =
        guard {
            val document = entries()[name] ?: return@guard null
            try {
                resolver.openInputStream(document)?.use { stream -> stream.readBytes() }
            } catch (_: FileNotFoundException) {
                null
            }
        }

    override fun write(
        name: String,
        bytes: ByteArray,
    ) = guard {
        val existing = entries()[name]
        if (existing != null) {
            checkNotNull(resolver.openOutputStream(existing, "wt")).use { it.write(bytes) }
            return@guard
        }
        // Prefix matches Syncthing's natively ignored temp pattern so partial writes aren't synced.
        val tempName = ".syncthing.$name.tmp"
        entries()[tempName]?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
        val temp = checkNotNull(DocumentsContract.createDocument(resolver, parent, BINARY_MIME_TYPE, tempName))
        var renamed: Uri? = null
        try {
            checkNotNull(resolver.openOutputStream(temp, "wt")).use { it.write(bytes) }
            val target = checkNotNull(DocumentsContract.renameDocument(resolver, temp, name))
            renamed = target
            val actualName = displayName(target)
            if (actualName != null && actualName != name) {
                runCatching { DocumentsContract.deleteDocument(resolver, target) }
                error("Planning file name was deduplicated to $actualName")
            }
        } catch (error: Exception) {
            if (renamed == null) runCatching { DocumentsContract.deleteDocument(resolver, temp) }
            throw error
        }
    }

    override fun delete(name: String) {
        guard {
            entries()[name]?.let {
                try {
                    DocumentsContract.deleteDocument(resolver, it)
                } catch (_: FileNotFoundException) {
                    folderProblem()?.let { problem -> throw PlanningFolderException(problem) }
                }
            }
        }
    }

    private fun displayName(document: Uri): String? =
        runCatching {
            resolver
                .query(document, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    val index = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
                }
        }.getOrNull()

    private fun <T> guard(block: () -> T): T =
        try {
            block()
        } catch (_: SecurityException) {
            throw PlanningFolderException(PlanningFolderProblem.ACCESS_LOST)
        } catch (error: FileNotFoundException) {
            folderProblem()?.let { throw PlanningFolderException(it) }
            throw error
        } catch (error: IllegalArgumentException) {
            folderProblem()?.let { throw PlanningFolderException(it) }
            throw error
        } catch (error: UnsupportedOperationException) {
            folderProblem()?.let { throw PlanningFolderException(it) }
            throw error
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
                val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val idIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                if (nameIndex < 0 || idIndex < 0) return@use emptyMap()
                buildMap {
                    while (cursor.moveToNext()) {
                        val name = cursor.getString(nameIndex)
                        val id = cursor.getString(idIndex)
                        if (name != null && id != null) put(name, DocumentsContract.buildDocumentUriUsingTree(tree, id))
                    }
                }
            }.orEmpty()
}
