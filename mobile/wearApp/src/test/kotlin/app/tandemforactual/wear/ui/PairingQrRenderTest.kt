package app.tandemforactual.wear.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.google.zxing.BinaryBitmap
import com.google.zxing.NotFoundException
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.io.ByteArrayOutputStream
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w240dp-h240dp-round-xhdpi")
class PairingQrRenderTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val qr = "tandemlink:1.AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA.BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB"

    /** Reads [bitmap] the way the phone's camera analysis does: luminance, hybrid binarizer, QR reader with no hints. */
    private fun read(bitmap: Bitmap): String {
        val pixels =
            IntArray(
                bitmap.width * bitmap.height,
            ).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }
        return try {
            QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(bitmap.width, bitmap.height, pixels)))).text
        } catch (error: NotFoundException) {
            throw AssertionError(describe(bitmap, pixels), error)
        }
    }

    /** What a failed read looked at: its size, how many pixels are dark and light, and the picture itself, so a CI log is enough. */
    private fun describe(
        bitmap: Bitmap,
        pixels: IntArray,
    ): String {
        val dark = pixels.count { (it and 0xFF) < HALF_LUMINANCE }
        val png = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val picture =
            if (png.size <= MAX_PICTURE_BYTES) {
                "png-base64: " + Base64.getEncoder().encodeToString(png)
            } else {
                "row runs (dark=#, light=.): " + rowRuns(bitmap, pixels)
            }
        val facts = "${bitmap.width}x${bitmap.height}: $dark dark and ${pixels.size - dark} light pixels, ${png.size} byte PNG"
        return "QR code not found in $facts\n$picture"
    }

    private fun rowRuns(
        bitmap: Bitmap,
        pixels: IntArray,
    ): String =
        (0 until bitmap.height step ROW_STEP).joinToString("|") { y ->
            val row = (0 until bitmap.width).map { x -> (pixels[y * bitmap.width + x] and 0xFF) < HALF_LUMINANCE }
            buildString {
                var start = 0
                for (x in 1..row.size) {
                    if (x == row.size || row[x] != row[start]) {
                        append(if (row[start]) '#' else '.').append(x - start)
                        start = x
                    }
                }
            }
        }

    private fun readRoot(): Bitmap =
        composeTestRule
            .onRoot()
            .captureToImage()
            .asAndroidBitmap()
            .copy(Bitmap.Config.ARGB_8888, false)

    private fun readsOn(surface: Color) {
        composeTestRule.setContent {
            Box(Modifier.fillMaxSize().background(surface).padding(16.dp)) {
                PairingQrCode(qr, "QR", Modifier.fillMaxSize())
            }
        }
        composeTestRule.waitForIdle()

        assertEquals(qr, read(readRoot()))
    }

    @Test
    fun theCodeReadsBackOnALightSurface() = readsOn(Color.White)

    @Test
    fun theCodeReadsBackOnADarkSurface() = readsOn(Color.Black)

    private companion object {
        const val HALF_LUMINANCE = 128
        const val MAX_PICTURE_BYTES = 60_000
        const val ROW_STEP = 4
    }
}
