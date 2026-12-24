package app.tandemforactual.wear.ui

import android.Manifest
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
import androidx.wear.compose.material3.AppScaffold
import app.tandemforactual.watch.link.PairingMethod
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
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
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(bitmap.width, bitmap.height, pixels)))).text
    }

    private fun readRoot(): Bitmap =
        composeTestRule
            .onRoot()
            .captureToImage()
            .asAndroidBitmap()
            .copy(Bitmap.Config.ARGB_8888, false)

    @Test
    fun theWatchScreenReadsBackOnARoundFaceAtFullAndHalfResolution() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        composeTestRule.setContent {
            TandemWearTheme {
                AppScaffold {
                    PairingScreen(
                        PairingMethod.QR_CODE,
                        { _, show ->
                            show(qr)
                            awaitCancellation()
                        },
                        {},
                        {},
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        val screen = readRoot()

        assertEquals(qr, read(screen))
        assertEquals(qr, read(Bitmap.createScaledBitmap(screen, screen.width / 2, screen.height / 2, true)))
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
}
