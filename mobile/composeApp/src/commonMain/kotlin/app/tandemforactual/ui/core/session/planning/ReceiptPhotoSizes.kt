package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.planning.ReceiptPhotoQuality
import app.tandemforactual.data.planning.ReceiptPhotos

/** The edges and JPEG qualities a photo steps down through, the size it aims for and the most it may take. */
private class ReceiptPhotoPreset(
    val steps: List<Pair<Int, Int>>,
    val targetBytes: Int,
    val maxBytes: Int,
)

private fun preset(quality: ReceiptPhotoQuality) =
    when (quality) {
        ReceiptPhotoQuality.SMALL -> {
            ReceiptPhotoPreset(listOf(1_000 to 50, 880 to 45, 720 to 40), 60 * 1024, 120 * 1024)
        }

        ReceiptPhotoQuality.STANDARD -> {
            ReceiptPhotoPreset(listOf(1_200 to 55, 1_024 to 50, 880 to 45, 720 to 40), 100 * 1024, 200 * 1024)
        }

        ReceiptPhotoQuality.HIGH -> {
            ReceiptPhotoPreset(
                listOf(1_600 to 70, 1_400 to 62, 1_200 to 55, 1_024 to 50),
                250 * 1024,
                ReceiptPhotos.MAX_PHOTO_BYTES,
            )
        }
    }

/** The size a photo at [quality] aims for, which is also what a typical receipt takes. */
internal fun receiptPhotoTargetBytes(quality: ReceiptPhotoQuality): Int = preset(quality).targetBytes

/** The most a photo at [quality] may take. */
internal fun receiptPhotoMaxBytes(quality: ReceiptPhotoQuality): Int = preset(quality).maxBytes

/**
 * Encodes a receipt photo at the largest edge and JPEG quality that fit the [quality] preset's target, stepping down
 * until one does. When none does, the smallest attempt is kept if it fits the preset's limit.
 */
internal fun fitReceiptPhoto(
    quality: ReceiptPhotoQuality,
    encode: (maxEdge: Int, jpegQuality: Int) -> ByteArray?,
): ByteArray? {
    val preset = preset(quality)
    var smallest: ByteArray? = null
    for ((edge, jpegQuality) in preset.steps) {
        val jpeg = encode(edge, jpegQuality) ?: break
        if (jpeg.size <= preset.targetBytes) return jpeg
        if (smallest == null || jpeg.size < smallest.size) smallest = jpeg
    }
    return smallest?.takeIf { it.size <= preset.maxBytes }
}
