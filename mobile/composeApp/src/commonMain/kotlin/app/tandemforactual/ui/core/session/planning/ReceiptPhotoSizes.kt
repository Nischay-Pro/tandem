package app.tandemforactual.ui.core.session.planning

import app.tandemforactual.data.planning.ReceiptPhotoQuality
import app.tandemforactual.data.planning.ReceiptPhotos

/** A longest edge in pixels and the JPEG quality to encode it at. */
private class ReceiptPhotoStep(
    val edge: Int,
    val jpegQuality: Int,
)

/** The steps a photo goes down through, the size it aims for and the most it may take. */
private class ReceiptPhotoPreset(
    val steps: List<ReceiptPhotoStep>,
    val targetBytes: Int,
    val maxBytes: Int,
)

private const val BYTES_PER_KIB = 1024

private fun preset(quality: ReceiptPhotoQuality) =
    when (quality) {
        ReceiptPhotoQuality.SMALL -> {
            ReceiptPhotoPreset(
                steps =
                    listOf(
                        ReceiptPhotoStep(edge = 1_000, jpegQuality = 50),
                        ReceiptPhotoStep(edge = 880, jpegQuality = 45),
                        ReceiptPhotoStep(edge = 720, jpegQuality = 40),
                    ),
                targetBytes = 60 * BYTES_PER_KIB,
                maxBytes = 120 * BYTES_PER_KIB,
            )
        }

        ReceiptPhotoQuality.STANDARD -> {
            ReceiptPhotoPreset(
                steps =
                    listOf(
                        ReceiptPhotoStep(edge = 1_200, jpegQuality = 55),
                        ReceiptPhotoStep(edge = 1_024, jpegQuality = 50),
                        ReceiptPhotoStep(edge = 880, jpegQuality = 45),
                        ReceiptPhotoStep(edge = 720, jpegQuality = 40),
                    ),
                targetBytes = 100 * BYTES_PER_KIB,
                maxBytes = 200 * BYTES_PER_KIB,
            )
        }

        ReceiptPhotoQuality.HIGH -> {
            ReceiptPhotoPreset(
                steps =
                    listOf(
                        ReceiptPhotoStep(edge = 1_600, jpegQuality = 70),
                        ReceiptPhotoStep(edge = 1_400, jpegQuality = 62),
                        ReceiptPhotoStep(edge = 1_200, jpegQuality = 55),
                        ReceiptPhotoStep(edge = 1_024, jpegQuality = 50),
                    ),
                targetBytes = 250 * BYTES_PER_KIB,
                maxBytes = ReceiptPhotos.MAX_PHOTO_BYTES,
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
    for (step in preset.steps) {
        val jpeg = encode(step.edge, step.jpegQuality) ?: break
        if (jpeg.size <= preset.targetBytes) return jpeg
        if (smallest == null || jpeg.size < smallest.size) smallest = jpeg
    }
    return smallest?.takeIf { it.size <= preset.maxBytes }
}
