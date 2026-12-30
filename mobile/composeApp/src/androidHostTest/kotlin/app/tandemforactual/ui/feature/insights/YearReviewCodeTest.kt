package app.tandemforactual.ui.feature.insights

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.PROJECT_URL
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class YearReviewCodeTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Box(Modifier.width(PICTURE_WIDTH).testTag(TAG)) { content() }
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun picture(): Bitmap = composeTestRule.onNodeWithTag(TAG).captureToImage().asAndroidBitmap()

    private fun read(bitmap: Bitmap): String {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val source = RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)), mapOf(DecodeHintType.TRY_HARDER to true)).text
    }

    @Test
    fun theSharedPictureIsTheSameSizeOnEveryScreenAndItsCodeReads() {
        var screen by mutableStateOf(Density(1.5f, fontScale = 1f))
        var layer: GraphicsLayer? = null
        var scope: CoroutineScope? = null
        show {
            val recorded = rememberGraphicsLayer()
            layer = recorded
            scope = rememberCoroutineScope()
            CompositionLocalProvider(LocalDensity provides screen) {
                YearReviewPoster(
                    AppState(),
                    report(),
                    includeAmounts = false,
                    artwork =
                        Modifier.drawWithContent {
                            val content = this
                            recorded.record { content.drawContent() }
                            drawLayer(recorded)
                        },
                )
            }
        }

        listOf(Density(1.5f, 1f), Density(2.6f, 1f), Density(4f, 1f), Density(2.6f, LARGE_TEXT)).forEach { density ->
            screen = density
            composeTestRule.waitForIdle()
            picture()
            var exported: Bitmap? = null
            composeTestRule.runOnIdle {
                checkNotNull(scope).launch {
                    exported = checkNotNull(layer).toImageBitmap().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
                }
            }
            composeTestRule.waitUntil { exported != null }
            val full = checkNotNull(exported)
            val small = Bitmap.createScaledBitmap(full, SCALED_WIDTH, full.height * SCALED_WIDTH / full.width, true)

            assertEquals(1200 to 1680, full.width to full.height)
            assertEquals(PROJECT_URL, read(full))
            assertEquals(PROJECT_URL, read(small))
        }
    }

    private fun report() =
        YearReviewFigures(
            year = 2026,
            throughDate = "2026-12-31",
            incomeMinor = 0,
            spendingMinor = 0,
            purchaseCount = 380,
            purchaseDayCount = 239,
            months = emptyList(),
            categories = emptyList(),
            allCategorySpending = emptyList(),
            categoryPurchaseCounts = emptyList(),
            debtBalanceReductionMinor = null,
            payees = emptyList(),
            largestPurchases = emptyList(),
            smallestPurchase = null,
            mostExpensiveDay = null,
            leastExpensiveDay = null,
            weekdayPurchaseCounts = emptyList(),
            busiestDay = null,
            previousYear = null,
            netWorthChangeMinor = null,
            accountClassChanges = emptyList(),
            unconvertedTransactionCurrencies = emptySet(),
            missingRateCurrencies = emptySet(),
        )

    private companion object {
        const val TAG = "picture"
        const val SCALED_WIDTH = 1000
        const val LARGE_TEXT = 2f
        val PICTURE_WIDTH = 304.dp
    }
}
