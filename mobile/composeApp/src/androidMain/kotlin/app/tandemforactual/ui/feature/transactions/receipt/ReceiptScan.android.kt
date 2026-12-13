package app.tandemforactual.ui.feature.transactions.receipt

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import app.tandemforactual.data.planning.ReceiptPhotoSettings
import app.tandemforactual.ui.core.HALF_TURN_DEGREES
import app.tandemforactual.ui.core.QUARTER_TURN_DEGREES
import app.tandemforactual.ui.core.RECEIPTS_CACHE_FOLDER
import app.tandemforactual.ui.core.THREE_QUARTER_TURN_DEGREES
import app.tandemforactual.ui.core.platform.ReceiptReader
import app.tandemforactual.ui.core.session.planning.fitReceiptPhoto
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal actual fun rememberReceiptScanner(
    readText: Boolean,
    photo: ReceiptPhotoSettings?,
    onStarted: (ImageBitmap?) -> Unit,
    onResult: (ReceiptScanResult) -> Unit,
): ReceiptScanner {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val started = rememberUpdatedState(onStarted)
    val result = rememberUpdatedState(onResult)
    val photoSettings = rememberUpdatedState(photo)
    var photoUri by rememberSaveable { mutableStateOf<String?>(null) }
    val read: (Uri) -> Unit = { uri ->
        started.value(null)
        scope.launch {
            result.value(scanPhoto(context, uri, readText, { photoSettings.value }) { started.value(it) })
        }
    }
    val camera =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
            photoUri?.takeIf { saved }?.let { read(Uri.parse(it)) }
        }
    val library =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(read) }
    val canTakePhoto = remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    val launchCamera = {
        val folder = File(context.cacheDir, RECEIPTS_CACHE_FOLDER).apply { mkdirs() }
        folder.listFiles()?.forEach(File::delete)
        val file = File(folder, "receipt-${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.receipts", file)
        photoUri = uri.toString()
        runCatching { camera.launch(uri) }.onFailure {
            result.value(ReceiptScanResult(null, "No camera app is available. Choose a photo instead."))
        }
    }
    val cameraPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) launchCamera() else result.value(ReceiptScanResult(null, CAMERA_OFF))
        }
    return remember(camera, library, canTakePhoto) {
        ReceiptScanner(
            canTakePhoto = canTakePhoto,
            takePhoto = {
                if (context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    launchCamera()
                } else {
                    cameraPermission.launch(Manifest.permission.CAMERA)
                }
            },
            choosePhoto = {
                library.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            readPhoto = { reference -> read(Uri.parse(reference)) },
        )
    }
}

private suspend fun readReceipt(
    context: Context,
    photo: Bitmap,
): ReceiptScanResult =
    withContext(Dispatchers.Default) {
        try {
            ReceiptReader(context).use { reader -> ReceiptScanResult(reader.read(photo)) }
        } catch (error: CancellationException) {
            throw error
        } catch (_: UnsatisfiedLinkError) {
            ReceiptScanResult(null, "Receipt reading isn’t available on this device.")
        } catch (_: Exception) {
            ReceiptScanResult(null, "Couldn’t read this receipt. Try a sharper photo.")
        }
    }

/** The photo as a JPEG small enough to keep with the transaction, in greyscale unless [settings] keep colour. */
internal fun receiptJpeg(
    photo: Bitmap,
    settings: ReceiptPhotoSettings,
): ByteArray? =
    fitReceiptPhoto(settings.quality) { edge, quality ->
        val scale = minOf(1f, edge.toFloat() / maxOf(photo.width, photo.height))
        val width = (photo.width * scale).roundToInt().coerceAtLeast(1)
        val height = (photo.height * scale).roundToInt().coerceAtLeast(1)
        val sized = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val paint =
            Paint(Paint.FILTER_BITMAP_FLAG).apply {
                if (!settings.colour) colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
            }
        try {
            Canvas(sized).drawBitmap(photo, null, Rect(0, 0, width, height), paint)
            ByteArrayOutputStream().use { out ->
                if (sized.compress(Bitmap.CompressFormat.JPEG, quality, out)) out.toByteArray() else null
            }
        } finally {
            sized.recycle()
        }
    }

private suspend fun scanPhoto(
    context: Context,
    uri: Uri,
    readText: Boolean,
    photoSettings: () -> ReceiptPhotoSettings?,
    onPicture: (ImageBitmap) -> Unit,
): ReceiptScanResult {
    val picture =
        withContext(Dispatchers.Default) { runCatching { loadUpright(context, uri) }.getOrNull() }
            ?: return ReceiptScanResult(null, PHOTO_UNREADABLE)
    val jpeg =
        photoSettings()?.let {
            withContext(
                Dispatchers.Default,
            ) { runCatching { receiptJpeg(picture, it) }.getOrNull() }
        }
    return if (readText) {
        onPicture(picture.asImageBitmap())
        readReceipt(context, picture).copy(photo = jpeg)
    } else {
        picture.recycle()
        jpeg?.let { ReceiptScanResult(emptyList(), photo = it) } ?: ReceiptScanResult(null, PHOTO_UNREADABLE)
    }
}

/** Decodes the photo turned upright and no larger than the reader needs. */
private fun loadUpright(
    context: Context,
    uri: Uri,
): Bitmap? {
    val resolver = context.contentResolver
    val decoded = decodeSampled(resolver, uri) ?: return null
    val rotation = exifRotation(resolver, uri)
    val scale = minOf(1f, MAX_RECEIPT_EDGE.toFloat() / maxOf(decoded.width, decoded.height))
    return if (rotation == 0f && scale == 1f) decoded else transformed(decoded, scale, rotation)
}

private fun decodeSampled(
    resolver: ContentResolver,
    uri: Uri,
): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_RECEIPT_EDGE) sample *= 2
    return resolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}

private fun exifRotation(
    resolver: ContentResolver,
    uri: Uri,
): Float =
    runCatching {
        resolver.openInputStream(uri)?.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> QUARTER_TURN_DEGREES
                ExifInterface.ORIENTATION_ROTATE_180 -> HALF_TURN_DEGREES
                ExifInterface.ORIENTATION_ROTATE_270 -> THREE_QUARTER_TURN_DEGREES
                else -> 0f
            }
        }
    }.getOrNull() ?: 0f

private fun transformed(
    decoded: Bitmap,
    scale: Float,
    rotation: Float,
): Bitmap {
    val matrix =
        Matrix().apply {
            postScale(scale, scale)
            postRotate(rotation)
        }
    val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
    if (upright !== decoded) decoded.recycle()
    return upright
}

private const val MAX_RECEIPT_EDGE = 2_000

private const val PHOTO_UNREADABLE = "Couldn’t open this photo. Choose another one."

private const val CAMERA_OFF = "Camera access is off for Tandem. Choose a photo instead."
