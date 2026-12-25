package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.Region
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class JurisdictionTimelineTest {
    private val india = JurisdictionPeriod("a", PeriodKind.RESIDENCE, Region.IN, "2018-01", "2023-06")
    private val us = JurisdictionPeriod("b", PeriodKind.RESIDENCE, Region.US, "2023-07")
    private val job = JurisdictionPeriod("c", PeriodKind.EMPLOYMENT, Region.US, "2023-08")

    @Test
    fun roundTripsThroughJson() {
        assertEquals(india, JurisdictionPeriod.fromJson("a", india.toJson()))
        assertEquals(us, JurisdictionPeriod.fromJson("b", us.toJson()))
        assertNull(JurisdictionPeriod.fromJson("x", JsonObject(mapOf("kind" to JsonPrimitive("RESIDENCE")))))
        assertNull(
            JurisdictionPeriod.fromJson("x", JsonObject(mapOf("kind" to JsonPrimitive("RESIDENCE"), "region" to JsonPrimitive("US")))),
        )
        assertNull(JurisdictionPeriod.fromJson("x", JsonObject(emptyMap())))
        assertEquals("Lived in", PeriodKind.RESIDENCE.label)
    }

    @Test
    fun findsWhereYouWereEachMonth() {
        val periods = listOf(india, us, job)
        assertTrue(india.covers("2023-06"))
        assertFalse(india.covers("2023-07"))
        assertTrue(us.covers("2030-01"))
        assertFalse(us.isCurrent.not())
        assertEquals(listOf(Region.IN), JurisdictionTimeline.regionsIn(periods, PeriodKind.RESIDENCE, "2020-05"))
        assertEquals(listOf(Region.US), JurisdictionTimeline.regionsIn(periods, PeriodKind.EMPLOYMENT, "2024-01"))
        assertEquals(emptyList(), JurisdictionTimeline.overlaps(periods))
        val dual = JurisdictionPeriod("d", PeriodKind.TAX_RESIDENCE, Region.IN, "2023-01", "2023-12")
        val usTax = JurisdictionPeriod("e", PeriodKind.TAX_RESIDENCE, Region.US, "2023-07")
        assertEquals(listOf(dual to usTax), JurisdictionTimeline.overlaps(periods + dual + usTax))
    }

    private var next = 0

    private fun move(
        periods: List<JurisdictionPeriod>,
        to: Region,
        month: String,
        newJob: Boolean,
        id: String,
    ) = JurisdictionTimeline.move(periods, to, month, newJob, id) { "n${next++}" }

    private fun apply(
        periods: List<JurisdictionPeriod>,
        changes: List<JurisdictionPeriod>,
    ) = periods.filter { old -> changes.none { it.id == old.id } } + changes

    @Test
    fun movesWithoutTouchingTaxResidence() {
        val tax = JurisdictionPeriod("t", PeriodKind.TAX_RESIDENCE, Region.US, "2023-07")
        val moved = move(listOf(india, us, job, tax), Region.CA, "2026-12", newJob = true, id = "m1")
        assertEquals(
            listOf(
                us.copy(through = "2026-11", marks = MoveMarks(ended = "m1")),
                JurisdictionPeriod("n0", PeriodKind.RESIDENCE, Region.CA, "2026-12", marks = MoveMarks(created = "m1")),
                job.copy(through = "2026-11", marks = MoveMarks(ended = "m1")),
                JurisdictionPeriod("n1", PeriodKind.EMPLOYMENT, Region.CA, "2026-12", marks = MoveMarks(created = "m1")),
            ),
            moved,
        )
        assertEquals("2023-07", move(listOf(us), Region.CA, "2023-07", false, "m").first().through)
        assertEquals(emptyList(), move(listOf(us), Region.US, "2026-12", false, "m"))
    }

    private fun savedMove() = apply(listOf(us, job), move(listOf(us, job), Region.CA, "2028-07", newJob = true, id = "m1"))

    @Test
    fun aSavedMoveCanBeFoundAndTakenBack() {
        val periods = savedMove()
        val planned = JurisdictionTimeline.plannedMove(periods, "2026-12")
        assertEquals(Region.CA, planned?.region)
        assertEquals("2028-07", planned?.from)
        assertNull(JurisdictionTimeline.plannedMove(periods, "2028-07"))
        assertNull(JurisdictionTimeline.plannedMove(listOf(us, job), "2026-12"))

        val added = JurisdictionTimeline.addedByMove(periods, requireNotNull(planned))
        assertEquals(listOf(PeriodKind.RESIDENCE, PeriodKind.EMPLOYMENT), added.map { it.kind })
        assertEquals(listOf(us, job), JurisdictionTimeline.withoutMove(periods, planned))
    }

    @Test
    fun takingBackLeavesWhatTheMoveNeverMade() {
        val handTax = JurisdictionPeriod("tax", PeriodKind.TAX_RESIDENCE, Region.CA, "2028-07")
        val handJob = JurisdictionPeriod("h", PeriodKind.EMPLOYMENT, Region.US, "2020-01", "2027-12")
        val handHome = JurisdictionPeriod("hh", PeriodKind.RESIDENCE, Region.CA, "2028-07", "2030-01")
        val periods = savedMove() + handTax + handJob + handHome
        val planned = requireNotNull(JurisdictionTimeline.plannedMove(periods, "2026-12"))
        val left = JurisdictionTimeline.withoutMove(periods, planned)
        assertEquals(listOf(us, job, handTax, handJob, handHome), left)
    }

    @Test
    fun twoMovesInARowAreTakenBackOneAtATime() {
        val first = savedMove()
        val both = apply(first, move(first, Region.UK, "2030-01", newJob = false, id = "m2"))
        val second = requireNotNull(JurisdictionTimeline.plannedMove(both, "2026-12"))
        assertEquals(Region.UK, second.region)
        val afterSecond = JurisdictionTimeline.withoutMove(both, second)
        assertEquals(first.toSet(), afterSecond.toSet())
        assertEquals(Region.CA, JurisdictionTimeline.plannedMove(afterSecond, "2026-12")?.region)
    }

    @Test
    fun aPeriodEditedByHandLosesItsMarkAndStays() {
        val periods = savedMove()
        val residence = periods.first { it.marks.created == "m1" && it.kind == PeriodKind.RESIDENCE }
        val edited = periods.map { if (it.id == residence.id) JurisdictionPeriod(it.id, it.kind, it.region, it.from, "2031-01") else it }
        assertNull(JurisdictionTimeline.plannedMove(edited, "2026-12"))
        val employment = edited.first { it.kind == PeriodKind.EMPLOYMENT && it.marks.created == "m1" }
        assertEquals(listOf(employment.id), JurisdictionTimeline.addedByMove(edited, employment).map { it.id })
    }

    @Test
    fun entriesFromAnotherDeviceWithoutMarksAreNeverTouched() {
        val fromOtherDevice = JurisdictionPeriod.fromJson("x", JurisdictionPeriod("x", PeriodKind.RESIDENCE, Region.CA, "2028-07").toJson())
        val periods = listOf(us.copy(through = "2028-06"), requireNotNull(fromOtherDevice))
        assertNull(JurisdictionTimeline.plannedMove(periods, "2026-12"))
        val stray = periods.last()
        assertEquals(emptyList(), JurisdictionTimeline.addedByMove(periods, stray))
        assertEquals(periods, JurisdictionTimeline.withoutMove(periods, stray))
        assertEquals(periods, JurisdictionTimeline.withoutMove(periods, stray.copy(marks = MoveMarks(created = "other"))))
    }

    @Test
    fun theMarksSurviveTheStoredFormat() {
        val moved = savedMove()
        assertEquals(moved, moved.map { JurisdictionPeriod.fromJson(it.id, it.toJson()) })
    }

    @Test
    fun reviewsPlansAfterAMove() {
        val steps = JurisdictionTimeline.review(Region.US, Region.IN, setOf("us-401k", "us-ira", "in-ppf", "gone"))
        assertEquals(
            listOf(
                RelocationStep.EmployerPlanEnds("us-401k"),
                RelocationStep.ReviewContributions("us-ira"),
                RelocationStep.ConsiderPlan("in-epf"),
                RelocationStep.ConsiderPlan("in-nps"),
                RelocationStep.SplitTaxYear(Region.US, Region.IN),
                RelocationStep.NewCurrency("INR"),
            ),
            steps,
        )
        assertEquals(
            listOf(RelocationStep.ConsiderPlan("ca-rrsp"), RelocationStep.ConsiderPlan("ca-tfsa"), RelocationStep.NewCurrency("CAD")),
            JurisdictionTimeline.review(null, Region.CA, emptySet()),
        )
        assertEquals(
            emptyList(),
            JurisdictionTimeline.review(Region.EU, Region.EU, emptySet()).filterIsInstance<RelocationStep.NewCurrency>(),
        )
        assertNull(JurisdictionTimeline.currencyOf(Region.GLOBAL))
    }
}
