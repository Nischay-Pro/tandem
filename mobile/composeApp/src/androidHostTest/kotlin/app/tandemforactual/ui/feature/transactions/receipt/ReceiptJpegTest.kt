package app.tandemforactual.ui.feature.transactions.receipt

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import app.tandemforactual.data.planning.ReceiptPhotoQuality
import app.tandemforactual.data.planning.ReceiptPhotoSettings
import app.tandemforactual.ui.core.session.planning.receiptPhotoMaxBytes
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReceiptJpegTest {
    /** A phone photo of a long receipt on a table: off-white paper, grainy background, 40 printed lines. */
    private fun receiptPhoto(): Bitmap {
        val width = 2_250
        val height = 4_000
        val random = Random(7)
        val photo = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val row = IntArray(width)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val onPaper = x in 450 until 1_800
                val base = if (onPaper) 236 else 96
                val grain = random.nextInt(-8, 9)
                val value = (base + grain).coerceIn(0, 255)
                row[x] = if (onPaper) Color.rgb(value, value - 3, value - 10) else Color.rgb(value - 20, value - 10, value)
            }
            photo.setPixels(row, 0, width, 0, y, width, 1)
        }
        val paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(30, 30, 30)
                textSize = 52f
                typeface = Typeface.MONOSPACE
            }
        Canvas(photo).apply {
            receiptLines.forEachIndexed { index, line -> drawText(line, 520f, 260f + index * 88f, paint) }
        }
        return photo
    }

    private val receiptLines =
        listOf("FRESH MARKET", "123 MAIN ST", "2026-11-20 14:32") +
            (1..34).map { "ITEM NUMBER $it".padEnd(24) + "${it % 9 + 1}.${(it * 7) % 100}".padStart(6, ' ') } +
            listOf("SUBTOTAL            172.45", "TAX                  14.23", "TOTAL               186.68")

    /** The share of the original's dark text pixels still dark in the encoded photo, compared at the encoded size. */
    private fun textKept(
        original: Bitmap,
        jpeg: ByteArray,
    ): Double {
        val decoded = assertNotNull(BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size))
        val reference = Bitmap.createScaledBitmap(original, decoded.width, decoded.height, true)
        val size = decoded.width * decoded.height
        val before = IntArray(size).also { reference.getPixels(it, 0, decoded.width, 0, 0, decoded.width, decoded.height) }
        val after = IntArray(size).also { decoded.getPixels(it, 0, decoded.width, 0, 0, decoded.width, decoded.height) }
        var text = 0
        var kept = 0
        for (index in before.indices) {
            if (Color.red(before[index]) < DARK) {
                text++
                if (Color.red(after[index]) < DARK + 30) kept++
            }
        }
        return kept.toDouble() / text
    }

    private fun isGrey(jpeg: ByteArray): Boolean {
        val decoded = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
        return (0 until decoded.height step 37).all { y ->
            (0 until decoded.width step 41).all { x ->
                val c = decoded.getPixel(x, y)
                maxOf(Color.red(c), Color.green(c), Color.blue(c)) - minOf(Color.red(c), Color.green(c), Color.blue(c)) <= 6
            }
        }
    }

    @Test
    fun everySizeStaysWithinItsLimitAndKeepsTheTextReadable() {
        val photo = receiptPhoto()
        for (quality in ReceiptPhotoQuality.entries) {
            val jpeg = assertNotNull(receiptJpeg(photo, ReceiptPhotoSettings(keep = true, quality = quality)), quality.name)
            assertTrue(jpeg.size <= receiptPhotoMaxBytes(quality), "${quality.name} is ${jpeg.size} bytes")
            assertTrue(isGrey(jpeg), "${quality.name} isn't greyscale")
            assertTrue(textKept(photo, jpeg) >= 0.8, "${quality.name} kept ${textKept(photo, jpeg)} of the text")
        }
    }

    @Test
    fun colourPhotosKeepTheirColour() {
        val jpeg = assertNotNull(receiptJpeg(receiptPhoto(), ReceiptPhotoSettings(keep = true, colour = true)))
        assertTrue(!isGrey(jpeg))
        assertTrue(jpeg.size <= receiptPhotoMaxBytes(ReceiptPhotoQuality.STANDARD))
    }

    private companion object {
        const val DARK = 110
    }
}
