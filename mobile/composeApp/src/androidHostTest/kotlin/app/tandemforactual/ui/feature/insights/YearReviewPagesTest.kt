package app.tandemforactual.ui.feature.insights

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.design.theme.TandemSeason
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class YearReviewPagesTest {
    @Test
    fun aFullYearShowsEveryPageInOrder() {
        val content =
            YearReviewContent(
                activity = true,
                money = true,
                ride = true,
                categories = true,
                payees = true,
                moments = true,
                facts = true,
                balances = true,
            )
        assertEquals(YearReviewPageKind.entries, yearReviewPageKinds(content))
    }

    @Test
    fun aPageWithoutDataIsLeftOut() {
        val content = YearReviewContent(activity = true, money = true, categories = true)
        assertEquals(
            listOf(YearReviewPageKind.COVER, YearReviewPageKind.MONEY, YearReviewPageKind.CATEGORIES, YearReviewPageKind.FINISH),
            yearReviewPageKinds(content),
        )
    }

    @Test
    fun aQuietYearKeepsItsCoverBalancesAndFinish() {
        assertEquals(
            listOf(YearReviewPageKind.COVER, YearReviewPageKind.BALANCES, YearReviewPageKind.FINISH),
            yearReviewPageKinds(YearReviewContent(money = true, facts = true, balances = true)),
        )
    }

    @Test
    fun theSeasonsRunFromSpringToAWinterNight() {
        val spring = TandemSeason.SPRING_MORNING
        val summer = TandemSeason.SUMMER_NOON
        val autumn = TandemSeason.AUTUMN_DUSK
        val dusk = TandemSeason.WINTER_DAWN
        val night = TandemSeason.WINTER_NIGHT
        assertEquals(
            listOf(spring, spring, summer, summer, summer, autumn, autumn, dusk, night),
            List(9) { yearReviewSeason(it, 9) },
        )
        assertEquals(listOf(spring, summer, autumn, night), List(4) { yearReviewSeason(it, 4) })
        assertEquals(listOf(spring, summer, night), List(3) { yearReviewSeason(it, 3) })
        assertEquals(spring, yearReviewSeason(0, 1))
        (2..9).forEach { count ->
            val seasons = List(count) { yearReviewSeason(it, count) }
            assertEquals(spring, seasons.first())
            assertEquals(night, seasons.last())
        }
    }

    @Test
    fun anOverspentYearIsWarm() {
        assertEquals(YearReviewTone.WARM, yearReviewTone(YearReviewPageKind.MONEY, overspent = true))
        assertEquals(YearReviewTone.POSITIVE, yearReviewTone(YearReviewPageKind.MONEY, overspent = false))
    }

    @Test
    fun oneExtremeMonthStillMakesAGentleRide() {
        val hills = yearReviewHills(List(11) { 100L } + 10_000L)
        assertEquals(12, hills.size)
        assertTrue(hills.all { it in 0f..1f })
        assertTrue(hills[0] > 0.05f)
        assertEquals(hills.max(), hills.last())
    }

    @Test
    fun aYearWithoutSpendingIsFlat() {
        assertEquals(listOf(0f, 0f), yearReviewHills(listOf(0L, -5L)))
    }

    @Test
    fun aTouchPicksTheMonthUnderIt() {
        assertEquals(0, yearReviewMonthAt(-4f, 120f, 12))
        assertEquals(6, yearReviewMonthAt(65f, 120f, 12))
        assertEquals(11, yearReviewMonthAt(120f, 120f, 12))
    }

    @Test
    fun mountainsStandToScaleAndALevelYearStopsShort() {
        assertEquals(listOf(0f, 0.5f, 1f, 0f), yearReviewMountainShares(listOf(0L, 50L, 100L, -20L)))
        assertEquals(listOf(0f, 0f), yearReviewMountainShares(listOf(0L, 0L)))
        assertEquals(listOf(0.6f, 0.6f), yearReviewMountainShares(listOf(70L, 70L)))
    }

    @Test
    fun sharingTandemHandsOverTheSentenceAndTheAddressOnly() {
        assertEquals("I rode. https://github.com/Nischay-Pro/tandem", yearReviewShareText("I rode."))
    }

    @Test
    fun theRidgePassesThroughEveryMonthWithoutOvershooting() {
        val line = YearReviewRidgeLine(0f, 60f, listOf(100f, 90f, 20f, 80f, 80f, 0f))
        line.values.forEachIndexed { index, value -> assertEquals(value, line.at(5f + 10f * index), 0.01f) }
        line.values.zipWithNext().forEachIndexed { index, (from, to) ->
            val between = minOf(from, to) - 0.01f..maxOf(from, to) + 0.01f
            (0..10).forEach { assertTrue(line.at(5f + 10f * index + it) in between) }
        }
    }

    @Test
    fun theHighestMonthIsARoundSummitWhereverItFalls() {
        // Months 132 apart with the ground at 300, the highest standing 70% of a month's width above it.
        listOf(0, 7, 11).forEach { peak ->
            val values = List(12) { if (it == peak) 208f else 300f }
            val line = YearReviewRidgeLine(0f, 1584f, values, 300f)
            val summit = 66f + 132f * peak
            assertEquals(208f, line.at(summit), 0.01f)
            (-400..1984 step 4).forEach { assertTrue(line.at(it.toFloat()) >= 207.99f) }
            listOf(-132f, -66f, 66f, 132f).forEach { assertTrue(line.at(summit + it) > 220f) }
            assertTrue(kotlin.math.abs(yearReviewStance(line, summit, 26f).degrees) < 5f)
            (-400..1984).forEach { assertTrue(kotlin.math.abs(line.at(it + 1f) - line.at(it.toFloat())) < 1.2f) }
            assertEquals(300f, line.at(-400f), 0.01f)
            assertEquals(300f, line.at(1984f), 0.01f)
        }
    }

    @Test
    fun theLandRunsOnPastThePageAndComesDownWithoutAWall() {
        assertEquals(0f, yearReviewEdgeFall(0f, 400f, 200f))
        assertEquals(0f, yearReviewEdgeFall(400f, 400f, 200f))
        assertEquals(0.5f, yearReviewEdgeFall(-100f, 400f, 200f))
        assertEquals(0.5f, yearReviewEdgeFall(500f, 400f, 200f))
        assertEquals(1f, yearReviewEdgeFall(600f, 400f, 200f))
        assertEquals(1f, yearReviewEdgeFall(-1f, 400f, 0f))
        assertEquals(0f, yearReviewEdgeReach(0f, 400f, 200f))
        assertEquals(120f, yearReviewEdgeReach(0.1f, 400f, 200f), 0.01f)
        assertEquals(200f, yearReviewEdgeReach(1f, 400f, 200f))
    }

    @Test
    fun theRangeLiesDownBesideTheWords() {
        assertEquals(1f, yearReviewCalm(0f, 0f, 100f))
        assertEquals(0f, yearReviewCalm(250f, 300f, 100f))
        assertEquals(0.5f, yearReviewCalm(300f, 300f, 100f))
        assertEquals(1f, yearReviewCalm(350f, 300f, 100f))
    }

    @Test
    fun aLowOrHingedWindowSetsThePageSideBySide() {
        assertTrue(yearReviewColumnsFit(null, 923.dp, 411.dp))
        assertTrue(!yearReviewColumnsFit(null, 411.dp, 923.dp))
        assertTrue(!yearReviewColumnsFit(null, 500.dp, 400.dp))
        assertEquals(400.dp, yearReviewAboveFold(495f to 15f, 95.dp))
        assertEquals(0.dp, yearReviewAboveFold(40f to 15f, 95.dp))
    }

    @Test
    fun oneMonthAloneHasNoMonthPage() {
        assertTrue(!yearReviewMonthsToCompare(List(12) { if (it == 11) 500L else 0L }))
        assertTrue(yearReviewMonthsToCompare(List(12) { if (it > 9) 500L else 0L }))
    }

    @Test
    fun bothWheelsStandOnTheRidgeAndTheLeanIsLimited() {
        // No two months are further apart than the chart lets them be: 70% of a month's width.
        val line = YearReviewRidgeLine(0f, 600f, listOf(100f, 90f, 30f, 80f, 80f, 10f))
        (0..600 step 5).forEach { x ->
            val stance = yearReviewStance(line, x.toFloat(), 25f)
            val lean = stance.degrees * kotlin.math.PI.toFloat() / 180f
            assertTrue(stance.degrees in -45f..45f)
            listOf(-25f, 25f).forEach { along ->
                val wheel = stance.middle.y + along * kotlin.math.sin(lean)
                assertEquals(line.at(x + along * kotlin.math.cos(lean)), wheel, 0.5f)
            }
        }
    }

    @Test
    fun snowLiesOnTheHighestMonthOnly() {
        assertEquals(1, yearReviewSnowPeak(listOf(10f, 100f, 95f)))
        assertEquals(null, yearReviewSnowPeak(listOf(95f, 100f, 0f)))
        assertEquals(null, yearReviewSnowPeak(listOf(0f, 0f)))
    }

    @Test
    fun theSunHasSetBeforeTheMoonShows() {
        assertEquals(0f, yearReviewSunk(0f))
        assertEquals(1f, yearReviewSunk(0.5f))
        assertEquals(1f, yearReviewSunk(1f))
        val steps = (0..100).map { it / 100f }
        steps.zipWithNext { from, to -> assertTrue(yearReviewSunk(to) - yearReviewSunk(from) in 0f..0.04f) }
        steps.forEach { assertTrue(yearReviewSunk(it) == 1f || yearReviewSunk(1f - it) == 1f) }
    }

    @Test
    fun theGallopLoopsAndItsLegsKeepTheirLength() {
        listOf(true, false).forEach { front ->
            assertEquals(0f, (yearReviewHoof(0f, front) - yearReviewHoof(0.99999f, front)).getDistance(), 0.01f)
            (0..100).forEach {
                val stride = it / 100f
                val knee = yearReviewKnee(stride, front)
                val hoof = yearReviewHoof(stride, front)
                assertEquals(UPPER_LEG, knee.getDistance(), 0.01f)
                assertEquals(LOWER_LEG, (hoof - knee).getDistance(), 0.01f)
                assertTrue(yearReviewBend(stride, front) in 0f..61f)
                assertTrue((yearReviewHoof(stride + 0.01f, front) - hoof).getDistance() < 1.2f)
            }
        }
        assertEquals(yearReviewStride(0.3f, 0.1f, moving = false), yearReviewStride(5.7f, 0f, moving = false))
    }

    @Test
    fun frontAndHindHoovesStayOnTheirOwnHalves() {
        (0..100).forEach {
            assertTrue(6.5f - 2f + yearReviewHoof(it / 100f, front = true).x > 0f)
            assertTrue(-7.5f + yearReviewHoof(it / 100f, front = false).x < 0f)
        }
    }

    @Test
    fun theSleighGlidesBetweenFramesAlongOneSmoothPath() {
        val apex = Offset(300f, 500f)

        fun flight(x: Float) = yearReviewFlight(x, 400f, apex, lowest = 540f, depth = 120f, margin = 100f)
        (0..600).forEach {
            val seconds = it / 120f
            val next = (it + 1) / 120f
            assertTrue(kotlin.math.abs(yearReviewSleighSway(next) - yearReviewSleighSway(seconds)) < 0.02f)
            assertTrue(kotlin.math.abs(yearReviewSleighTip(next) - yearReviewSleighTip(seconds)) < 0.02f)
            val from = flight(-100f + it)
            val to = flight(-99f + it)
            assertTrue(from.x in 500f..540.01f)
            assertTrue(kotlin.math.abs(to.x - from.x) < 1f && kotlin.math.abs(to.y - from.y) < 0.2f)
        }
    }

    @Test
    fun theSkyReachesTheNightThroughRoseAndViolet() {
        fun sky(fraction: Float) = yearReviewThroughDusk(Color.White, Color.Red, Color.Blue, Color.Black, fraction)
        assertEquals(Color.White, sky(0f))
        assertEquals(Color.Black, sky(1f))
        assertTrue(sky(1f / 3f).red > 0.99f && sky(1f / 3f).green < 0.01f)
        assertTrue(sky(2f / 3f).blue > 0.99f && sky(2f / 3f).red < 0.01f)
    }

    @Test
    fun everyMonthOfARideTakesTheSameTime() {
        assertEquals(1200, yearReviewRideMillis(0f, 1f))
        assertEquals(6600, yearReviewRideMillis(0f, 7f))
        assertEquals(yearReviewRideMillis(0f, 11f), yearReviewRideMillis(11f, 0f))
        assertEquals(0, yearReviewRideMillis(4f, 4f))
        listOf(1f, 7f, 11f).forEach { months ->
            val millis = yearReviewRideMillis(0f, months)
            val ramp = yearReviewRideRamp(millis)

            fun at(time: Float) = months * yearReviewRideShare(time / millis, ramp)
            assertEquals(months, at(millis.toFloat()), 0.001f)
            assertEquals(100f / 900f, at(millis / 2f + 50f) - at(millis / 2f - 50f), 0.001f)
        }
    }

    @Test
    fun theWheelsOnlyTurnTheWayThePagesGo() {
        val angles = (0..900).map { yearReviewWheelAngle(it / 100f) }
        angles.zipWithNext { from, to -> assertTrue(to - from in 0.14f..0.16f) }
    }

    @Test
    fun cloudsNeitherPopNorJumpFromPageToPage() {
        val strengths = listOf(1f, 0.7f, 0f)
        val tops = listOf(600f, 400f, 900f)

        fun sky(step: Int): Offset {
            val from = (step / 100).coerceAtMost(1)
            return yearReviewSkyBetween(step / 100f - from, strengths[from], strengths[from + 1], tops[from], tops[from + 1])
        }
        (0..200).forEach {
            val from = (it / 100).coerceAtMost(1)
            assertTrue(sky(it).x >= minOf(strengths[from], strengths[from + 1]) - 0.001f)
        }
        (0 until 199).forEach {
            assertTrue(kotlin.math.abs(sky(it + 1).x - sky(it).x) < 0.01f)
            assertTrue(kotlin.math.abs(sky(it + 1).y - sky(it).y) < 8f)
        }
        assertEquals(400f, sky(150).y)
    }
}
