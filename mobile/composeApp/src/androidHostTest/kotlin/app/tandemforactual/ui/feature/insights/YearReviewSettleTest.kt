package app.tandemforactual.ui.feature.insights

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.room3.useReaderConnection
import app.tandemforactual.api.client.TandemApiClient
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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * Every page comes to rest at every kind of window and text size, with names far longer than usual. A layout that keeps
 * going fails from inside itself, where waiting for it would never end.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
class YearReviewSettleTest(
    private val window: Window,
    private val scale: Float,
) {
    data class Window(
        val qualifiers: String,
        val hinge: WindowHinge? = null,
        val fold: TabletopFold? = null,
    )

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

    @Before
    fun createTables() = runBlocking { database.useReaderConnection { } }

    @After
    fun stopSessionWork() = runBlocking { session.stopWork() }

    @Test
    fun everyPageComesToRest() {
        var page by mutableIntStateOf(0)
        var placed = 0
        var deadline = System.nanoTime() + LIMIT_NANOS
        var seen = 0f
        val report = yearReviewLayoutReport(LONG_CATEGORIES, LONG_PAYEES)
        composeTestRule.setContent {
            seen = LocalDensity.current.fontScale
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(
                    LocalWindowHinge provides window.hinge,
                    LocalTabletopFold provides window.fold,
                    LocalYearReviewSettled provides {
                        check(++placed < MOST_PLACINGS && System.nanoTime() < deadline) { "page $page doesn't come to rest" }
                    },
                ) {
                    key(page) {
                        val actions = YearReviewStoryActions(page, {}, {}, {}, {})
                        YearReviewStory(state, navigation, session, emptyList(), null, LAYOUT_YEAR, report, actions)
                    }
                }
            }
        }
        YearReviewPageKind.entries.indices.forEach { index ->
            composeTestRule.runOnIdle {
                placed = 0
                deadline = System.nanoTime() + LIMIT_NANOS
                page = index
            }
            composeTestRule.waitForIdle()
        }
        assertEquals(scale, seen)
    }

    companion object {
        private const val LIMIT_NANOS = 30_000_000_000L
        private const val MOST_PLACINGS = 20_000

        private val WINDOWS =
            listOf(
                Window("w360dp-h640dp-mdpi"),
                Window("w411dp-h923dp-mdpi"),
                Window("w923dp-h411dp-land-mdpi"),
                Window("w600dp-h960dp-mdpi"),
                Window("w960dp-h600dp-land-mdpi"),
                Window("w852dp-h883dp-mdpi", hinge = WindowHinge(420f, 432f)),
                Window("w411dp-h1005dp-mdpi", fold = TabletopFold(495f, 510f, 1005f)),
                Window("w360dp-h380dp-mdpi"),
            )

        private val LONG_PAYEES =
            listOf(
                "Stadtwerke Versorgungsgesellschaft Nordrhein-Westfalen",
                "Kraftfahrzeugreparaturwerkstatt Müller & Söhne",
                "Fluggesellschaftsbuchungszentrale",
                "Meeresblickhotelbetriebsgesellschaft",
                "Lebensmittelgroßhandlung am Hauptbahnhof",
            )

        private val LONG_CATEGORIES =
            listOf(
                YearReviewCategory("rent", "Wohnungsmietenebenkostenvorauszahlung", 2_220_000),
                YearReviewCategory("groceries", "Lebensmittel und Haushaltsverbrauchsgüter", 716_881),
                YearReviewCategory("car", "Kraftfahrzeugfinanzierungsrate", 384_000),
                YearReviewCategory("investing", "Altersvorsorgeaufwendungen", 360_000),
                YearReviewCategory("dining", "Restaurantbesuche und Außer-Haus-Verpflegung", 236_443),
            )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} at {1}")
        fun cases(): List<Array<Any>> = WINDOWS.flatMap { window -> listOf(1f, 1.3f, 2f).map { arrayOf<Any>(window, it) } }
    }
}
