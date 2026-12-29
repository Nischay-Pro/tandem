package app.tandemforactual.ui.feature.insights

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.room3.useReaderConnection
import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.ui.TestDatabases
import app.tandemforactual.ui.app.LocalWindowHinge
import app.tandemforactual.ui.app.WindowHinge
import app.tandemforactual.ui.core.session.TandemMobileSession
import app.tandemforactual.ui.core.session.stopWork
import app.tandemforactual.ui.core.state.AppNavigation
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.LocalTabletopFold
import app.tandemforactual.ui.design.theme.TabletopFold
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/** Draws every view of every page to build/year-review-pages, one sheet for each window, text size and theme. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class YearReviewRenderTest(
    private val window: Window,
    private val scale: Float,
    private val dark: Boolean,
) {
    data class Window(
        val name: String,
        val qualifiers: String,
        val hinge: WindowHinge? = null,
        val fold: TabletopFold? = null,
        /** The status and gesture bars' heights, which the sheets would otherwise leave out. */
        val bars: Pair<Int, Int>? = null,
    ) {
        override fun toString() = name
    }

    @get:Rule(order = 0)
    val databases = TestDatabases()

    @get:Rule(order = 1)
    val screen =
        object : ExternalResource() {
            override fun before() {
                RuntimeEnvironment.setQualifiers(window.qualifiers)
                RuntimeEnvironment.setFontScale(scale)
            }
        }

    @get:Rule(order = 2)
    val composeTestRule = createComposeRule()

    private val database = databases.open()
    private val session = databases.track(TandemMobileSession(TandemApiClient(), database, { 1_000L }))
    private val state = AppState().apply { selectedBudgetId = "budget" }
    private val navigation =
        AppNavigation(open = {}, reset = {}, replaceTop = {}, newTransaction = {}, selectTab = {}, back = {}, backToList = {})

    private val report =
        yearReviewLayoutReport().copy(
            accountClassChanges =
                listOf(
                    YearReviewAccountClassChange(AccountClass.EVERYDAY, 1_898_858),
                    YearReviewAccountClassChange(AccountClass.INVESTMENT, 510_402),
                    YearReviewAccountClassChange(AccountClass.RETIREMENT, 120_000),
                    YearReviewAccountClassChange(AccountClass.DEBT, 309_987),
                ),
        )

    @Before
    fun createTables() = runBlocking { database.useReaderConnection { } }

    @After
    fun stopSessionWork() = runBlocking { session.stopWork() }

    @Test
    fun drawsEveryView() {
        var page by mutableIntStateOf(0)
        lateinit var view: View
        composeTestRule.setContent {
            view = LocalView.current
            TandemTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(
                    LocalWindowHinge provides window.hinge,
                    LocalTabletopFold provides window.fold,
                    LocalYearReviewDrawn provides { what, box ->
                        // Each frame reports its trees anew, and none where the ground is left out.
                        if (what == "ground") drawn.keys.removeAll { "tree" in it }
                        drawn[what] = box
                    },
                ) {
                    key(page) {
                        val actions = YearReviewStoryActions(page, {}, {}, {}, {})
                        YearReviewStory(state, navigation, session, emptyList(), null, LAYOUT_YEAR, report, actions)
                    }
                }
            }
        }
        val pictures = mutableListOf<Bitmap>()
        YearReviewPageKind.entries.indices.forEach { index ->
            composeTestRule.runOnIdle {
                // The first page is already on screen and isn't drawn again, so what it reported stays.
                if (page != index) drawn.clear()
                page = index
            }
            composeTestRule.waitForIdle()
            // A page composed anew listens anew, and hears of no bars until they are sent again.
            window.bars?.let { (status, gesture) -> setBars(view, status, gesture) }
            pictures += picture()
            if (index == 0 && scale == 1f) assertRidersOnTheCover()
            var turns = 0
            while (turns++ < MOST_VIEWS && showMore()) pictures += picture()
        }

        val name = "${window.name}-${(scale * PERCENT).toInt()}-${if (dark) "dark" else "light"}"
        val file = File(File("build/year-review-pages").apply { mkdirs() }, "$name.png")
        file.outputStream().use { sheet(pictures).compress(Bitmap.CompressFormat.PNG, PERCENT, it) }
        assertTrue(file.length() > 0, file.absolutePath)
        // After the sheet is written, so that a failure can be looked at.
        assertTrue(cut.isEmpty() && crossed.isEmpty(), "cut by a view's edge: $cut; drawn over one another: $crossed")
    }

    /** Behind the words, or on the road that ends them where they take views of their own. */
    private fun assertRidersOnTheCover() {
        val ownRoad =
            nodes(hasTestTag(YEAR_REVIEW_CLOSING_TAG)).any { it.layoutInfo.isPlaced && it.boundsInRoot.height > 0f }
        assertTrue(drawn.getValue("riders") != Rect.Zero || ownRoad, "no riders on the cover: $drawn")
    }

    private fun setBars(
        view: View,
        status: Int,
        gesture: Int,
    ) {
        composeTestRule.runOnUiThread {
            val insets =
                WindowInsetsCompat
                    .Builder()
                    .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, status, 0, 0))
                    .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, gesture))
                    .build()
            ViewCompat.dispatchApplyWindowInsets(view, insets)
        }
        composeTestRule.waitForIdle()
    }

    private val cut = mutableSetOf<String>()
    private val crossed = mutableSetOf<String>()
    private val drawn = mutableMapOf<String, Rect>()

    private fun picture(): Bitmap {
        val texts = SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)
        composeTestRule.onAllNodes(texts, useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
            val shown = node.boundsInRoot.height
            if (shown > 0f && shown < node.size.height - 1f) cut += node.config[SemanticsProperties.Text].joinToString()
        }
        val picture = composeTestRule.onRoot().captureToImage().asAndroidBitmap()
        checkShadows()
        checkScene()
        return picture
    }

    private fun nodes(matcher: SemanticsMatcher) = composeTestRule.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes()

    /** A card stands whole, with room for its shadow before the scrolling column cuts. These windows are 1 px a dp. */
    private fun checkShadows() {
        nodes(hasTestTag(YEAR_REVIEW_CARD_TAG)).forEach { card ->
            val shown = card.boundsInRoot
            if (shown.height <= 0f) return@forEach
            var column = card.parent
            while (column != null && SemanticsProperties.VerticalScrollAxisRange !in column.config) column = column.parent
            val end = column?.boundsInRoot?.bottom ?: return@forEach
            if (shown.height < card.size.height - 1f || shown.bottom + YEAR_REVIEW_VIEW_EDGE.value > end + 1f) {
                cut += "a card at $shown in a column ending at $end"
            }
        }
    }

    /** No card lies over words; Santa keeps clear of the riders and the button; a road goes right across. */
    private fun checkScene() {
        // Parts measured to be packed are never placed, and so never drawn.
        val texts = nodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).filter { it.layoutInfo.isPlaced }
        val words = texts.map { it.boundsInRoot }
        val buttons = nodes(hasClickAction() and hasAnyDescendant(hasText("Share Tandem"))).map { it.boundsInRoot }
        val cardNodes = nodes(hasTestTag(YEAR_REVIEW_CARD_TAG))
        val cards = cardNodes.map { it.boundsInRoot }
        cardNodes.filter { it.layoutInfo.isPlaced }.forEach { card ->
            texts
                .filter { text -> generateSequence(text) { it.parent }.none { it.id == card.id } }
                .filter { it.boundsInRoot.height > 0f && it.boundsInRoot.overlaps(card.boundsInRoot) }
                .forEach {
                    val said = it.config[SemanticsProperties.Text].joinToString()
                    crossed += "a card at ${card.boundsInRoot} over \"$said\" at ${it.boundsInRoot}"
                }
        }
        val chart = nodes(hasContentDescription("Spending by month", substring = true)).firstOrNull { it.layoutInfo.isPlaced }
        val across =
            composeTestRule
                .onRoot()
                .fetchSemanticsNode()
                .size.width
        val cues = nodes(hasContentDescription("Show more")).map { it.boundsInRoot }
        drawn.filterValues { it != Rect.Zero }.forEach { (what, box) ->
            val riders = listOfNotNull(drawn["riders"]?.takeIf { it != Rect.Zero })
            val kept =
                when {
                    what == "santa" -> words + buttons + cards + riders
                    "tree" in what -> words + cues
                    what == "chart card" -> words
                    else -> emptyList()
                }
            // The chart reports where things are within itself.
            val placed = if (what.startsWith("chart")) box.translate(checkNotNull(chart) { what }.positionInRoot) else box
            kept.filter { it.height > 0f && it.overlaps(placed) }.forEach { crossed += "$what $placed over $it" }
            if (what == "road" && box.width < across) crossed += "the road ends at ${box.width} of $across"
        }
    }

    private fun showMore(): Boolean {
        val cues = composeTestRule.onAllNodes(hasContentDescription("Show more"))
        val count = cues.fetchSemanticsNodes().size
        for (index in count - 1 downTo 0) cues[index].performClick()
        composeTestRule.waitForIdle()
        return count > 0
    }

    private fun sheet(pictures: List<Bitmap>): Bitmap {
        val width = pictures.first().width
        val height = pictures.first().height
        val across = minOf(pictures.size, maxOf(1, SHEET_WIDTH / (width + MARGIN)))
        val down = (pictures.size + across - 1) / across
        val sheet = Bitmap.createBitmap(across * (width + MARGIN), down * (height + MARGIN), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.MAGENTA)
        pictures.forEachIndexed { index, picture ->
            val left = index % across * (width + MARGIN)
            val top = index / across * (height + MARGIN)
            canvas.drawBitmap(picture, left.toFloat(), top.toFloat(), null)
        }
        return sheet
    }

    companion object {
        private const val MOST_VIEWS = 8
        private const val SHEET_WIDTH = 2_400
        private const val MARGIN = 8
        private const val PERCENT = 100

        private val WINDOWS =
            listOf(
                Window("small-phone", "w360dp-h640dp-mdpi"),
                Window("phone", "w411dp-h923dp-mdpi", bars = 52 to 24),
                Window("landscape", "w923dp-h411dp-land-mdpi", bars = 24 to 24),
                Window("tablet", "w600dp-h960dp-mdpi"),
                Window("tablet-side", "w960dp-h600dp-land-mdpi"),
                Window("unfolded", "w852dp-h883dp-mdpi", hinge = WindowHinge(420f, 432f)),
                Window("flip-half", "w411dp-h1005dp-mdpi", fold = TabletopFold(495f, 510f, 1005f)),
                Window("cover", "w361dp-h399dp-mdpi", bars = 26 to 24),
                Window("cover-tall-bar", "w361dp-h399dp-mdpi", bars = 52 to 24),
            )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} at {1} dark {2}")
        fun cases(): List<Array<Any>> =
            WINDOWS.flatMap { window ->
                listOf(1f, 2f).flatMap { scale ->
                    listOf(false, true).map { arrayOf<Any>(window, scale, it) }
                }
            }
    }
}
