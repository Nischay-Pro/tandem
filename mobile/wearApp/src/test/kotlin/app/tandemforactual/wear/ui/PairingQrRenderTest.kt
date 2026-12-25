package app.tandemforactual.wear.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.tandemforactual.wear.QR_SCREEN_FRACTION
import com.google.zxing.BinaryBitmap
import com.google.zxing.NotFoundException
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
        val dark = pixels.count { (it and 0xFF) < HALF_LUMINANCE }
        val facts = "${bitmap.width}x${bitmap.height}: $dark dark and ${pixels.size - dark} light pixels"
        assertTrue("The picture is one flat color, nothing was drawn: $facts", dark > 0 && dark < pixels.size)
        return try {
            QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(bitmap.width, bitmap.height, pixels)))).text
        } catch (error: NotFoundException) {
            throw AssertionError("QR code not found in $facts", error)
        }
    }

    /** What is composed, drawn by the view itself on the UI thread, with no copy of the window and no frame in between. */
    private fun readRoot(): Bitmap {
        val view = composeTestRule.onRoot().fetchSemanticsNode().root as View
        var picture: Bitmap? = null
        composeTestRule.runOnUiThread {
            picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
        }
        return checkNotNull(picture)
    }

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

    @Test
    fun theWholeCodeWithItsBorderFitsTheRoundFaceBelowTheTitle() {
        val face = 240f
        val side = QR_SCREEN_FRACTION * face
        val top = TITLE_HEIGHT_DP
        val centre = face / 2
        val corners =
            listOf(
                centre - side / 2 to top,
                centre + side / 2 to top,
                centre - side / 2 to top + side,
                centre + side / 2 to top + side,
            )

        corners.forEach { (x, y) -> assertTrue("corner $x,$y is off the round face", hypot(x - centre, y - centre) <= centre) }
    }

    private companion object {
        const val HALF_LUMINANCE = 128
        const val TITLE_HEIGHT_DP = 44f
    }
}
