package app.tandemforactual.ui.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ext.SdkExtensions
import androidx.annotation.RequiresExtension
import app.tandemforactual.ui.core.BYTES_PER_KILOBYTE
import app.tandemforactual.ui.core.PLAIN_TEXT_MIME_TYPE
import app.tandemforactual.ui.core.RECEIPTS_CACHE_FOLDER
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A PDF, or an HTML or text file such as a saved order confirmation; anything else isn't read as a document. */
internal fun sharedDocumentKind(
    mimeType: String?,
    name: String?,
): SharedDocumentKind? {
    val mime =
        mimeType
            ?.lowercase()
            ?.substringBefore(';')
            ?.trim()
            .orEmpty()
    val extension = name?.substringAfterLast('.', "")?.lowercase().orEmpty()
    return when {
        mime == "application/pdf" || extension == "pdf" -> SharedDocumentKind.PDF
        mime in TEXT_MIME_TYPES || extension in TEXT_EXTENSIONS -> SharedDocumentKind.TEXT
        else -> null
    }
}

/**
 * Reads a shared order confirmation or e-receipt file on the device into a new transaction. A PDF without readable text
 * has its first page drawn and read like a receipt photo.
 */
internal fun receiveSharedDocument(
    context: Context,
    uri: Uri,
    kind: SharedDocumentKind,
    scope: CoroutineScope,
) {
    scope.launch {
        val text =
            withContext(Dispatchers.IO) {
                runCatching { if (kind == SharedDocumentKind.PDF) pdfText(context, uri) else plainText(context, uri) }.getOrNull()
            }
        if (!text.isNullOrBlank()) {
            QuickActionEvents.shareText(text)
        } else if (kind == SharedDocumentKind.PDF) {
            withContext(Dispatchers.IO) { runCatching { drawFirstPdfPage(context, uri) }.getOrNull() }
                ?.let(QuickActionEvents::shareReceiptPhoto)
        }
    }
}

private fun plainText(
    context: Context,
    uri: Uri,
): String? =
    context.contentResolver.openInputStream(uri)?.use { stream ->
        val buffer = ByteArray(MAX_TEXT_BYTES)
        var size = 0
        while (size < buffer.size) {
            val read = stream.read(buffer, size, buffer.size - size)
            if (read < 0) break
            size += read
        }
        buffer.decodeToString(0, size)
    }

@SuppressLint("NewApi")
private fun pdfText(
    context: Context,
    uri: Uri,
): String? {
    val hasPdfText =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= PDF_TEXT_EXTENSION
    if (!hasPdfText) return null
    return context.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
        val renderer = PdfRenderer(descriptor)
        try {
            pagesText(renderer)
        } finally {
            renderer.close()
        }
    }
}

@RequiresExtension(extension = Build.VERSION_CODES.S, version = PDF_TEXT_EXTENSION)
private fun pagesText(renderer: PdfRenderer): String =
    (0 until minOf(renderer.pageCount, MAX_PDF_PAGES)).joinToString("\n") { index ->
        val page = renderer.openPage(index)
        try {
            page.textContents.joinToString("\n") { it.text }
        } finally {
            page.close()
        }
    }

private fun drawFirstPdfPage(
    context: Context,
    uri: Uri,
): String? =
    context.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
        val renderer = PdfRenderer(descriptor)
        try {
            if (renderer.pageCount == 0) null else drawPage(context, renderer.openPage(0))
        } finally {
            renderer.close()
        }
    }

private fun drawPage(
    context: Context,
    page: PdfRenderer.Page,
): String =
    try {
        val height = (page.height * PDF_PAGE_WIDTH.toFloat() / page.width).toInt().coerceIn(1, PDF_PAGE_WIDTH * 2)
        val bitmap = Bitmap.createBitmap(PDF_PAGE_WIDTH, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        val folder = File(context.cacheDir, RECEIPTS_CACHE_FOLDER).apply { mkdirs() }
        val file = File(folder, "order-${System.currentTimeMillis()}.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it) }
        bitmap.recycle()
        Uri.fromFile(file).toString()
    } finally {
        page.close()
    }

private val TEXT_MIME_TYPES = setOf(PLAIN_TEXT_MIME_TYPE, "text/html", "application/xhtml+xml", "message/rfc822")
private val TEXT_EXTENSIONS = setOf("txt", "htm", "html", "eml")
private const val MAX_TEXT_BYTES = 512 * BYTES_PER_KILOBYTE
private const val MAX_PDF_PAGES = 5
private const val PDF_TEXT_EXTENSION = 13
private const val PDF_PAGE_WIDTH = 1_400
private const val PNG_QUALITY = 100
