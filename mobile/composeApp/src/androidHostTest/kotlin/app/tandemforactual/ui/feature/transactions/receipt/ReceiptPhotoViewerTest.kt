package app.tandemforactual.ui.feature.transactions.receipt

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.planning.ReceiptPhotoSettings
import app.tandemforactual.ui.BUDGET
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.planning.saveReceiptPhoto
import app.tandemforactual.ui.core.session.planning.saveReceiptPhotoSettings
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.feature.transactions.components.NewTransactionReceiptPhoto
import app.tandemforactual.ui.newPlanningTestDatabase
import java.io.ByteArrayOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val TABLET = "w1280dp-h800dp"

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReceiptPhotoViewerTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val state = AppState().apply { selectedBudgetId = BUDGET }
    private var background = Color.Unspecified
    private var database: TandemDatabase? = null

    @After
    fun closeDatabase() {
        database?.close()
    }

    @Test
    fun theFullViewHidesThePageUnderIt() {
        show { ReceiptPhotoViewer(ImageBitmap(40, 60), onDismiss = {}) }

        assertCoversTheWindow()
    }

    @Test
    fun aSavedEntrysReceiptOpensOverThePageAndCloses() = opensAndClosesFromTheReceiptCard()

    @Test
    @Config(qualifiers = TABLET)
    fun aSavedEntrysReceiptFillsATabletAndCloses() = opensAndClosesFromTheReceiptCard()

    @Test
    fun aNewEntrysReceiptOpensOverThePageAndCloses() = opensAndClosesFromTheNewEntry()

    @Test
    @Config(qualifiers = TABLET)
    fun aNewEntrysReceiptFillsATabletAndCloses() = opensAndClosesFromTheNewEntry()

    private fun opensAndClosesFromTheReceiptCard() {
        val session = session()
        runBlocking {
            assertTrue(session.saveReceiptPhotoSettings(BUDGET, ReceiptPhotoSettings(keep = true)))
            assertTrue(session.saveReceiptPhoto(BUDGET, listOf("groceries"), receiptJpeg()))
        }
        show { TransactionReceiptCard(state, session, "groceries") }

        opensAndCloses(
            SemanticsMatcher("opens the receipt photo") {
                it.config.getOrNull(SemanticsActions.OnClick)?.label == "View receipt photo"
            },
        )
    }

    private fun opensAndClosesFromTheNewEntry() {
        val session = session()
        state.transactionReceiptPhoto = receiptJpeg()
        show { NewTransactionReceiptPhoto(state, session) }

        opensAndCloses(hasText("Receipt photo") and hasClickAction())
    }

    private fun opensAndCloses(opener: SemanticsMatcher) {
        // The photo decodes in the background, and a tap before that opens nothing.
        composeTestRule.waitUntil(5_000) {
            val ready = composeTestRule.onAllNodes(opener and isEnabled())
            if (!isOpen() && ready.fetchSemanticsNodes().isNotEmpty()) ready[0].performClick()
            isOpen()
        }
        assertCoversTheWindow()

        composeTestRule.onNodeWithText("Close").performClick()
        composeTestRule.waitUntil(5_000) { !isOpen() }
    }

    private fun isOpen() = composeTestRule.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty()

    private fun session() = TandemMobileSession(TandemApiClient(), newPlanningTestDatabase().also { database = it }, { 1_000L })

    private fun receiptJpeg(): ByteArray =
        ByteArrayOutputStream()
            .also { Bitmap.createBitmap(40, 60, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
            .toByteArray()

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                background = tandemPalette.background
                content()
            }
        }
    }

    private fun assertCoversTheWindow() {
        val pixels = composeTestRule.onNode(isDialog()).captureToImage().toPixelMap()

        listOf(2 to 2, 2 to pixels.height - 3, pixels.width - 3 to pixels.height / 2).forEach { (x, y) ->
            assertEquals(background, pixels[x, y], "the page shows through at $x, $y")
        }
    }
}
