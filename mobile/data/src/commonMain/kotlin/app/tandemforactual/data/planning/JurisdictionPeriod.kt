package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What a [JurisdictionPeriod] records. Each is kept apart: living somewhere doesn't decide where you're taxed. */
enum class PeriodKind(
    val label: String,
) {
    RESIDENCE("Lived in"),
    EMPLOYMENT("Worked in"),
    TAX_RESIDENCE("Tax resident of"),
}

/**
 * What a saved move left on a period: [created] is the move that added it, [ended] the move that closed it. A period
 * without a mark was never touched by a move, so taking a move back never touches it.
 */
data class MoveMarks(
    val created: String? = null,
    val ended: String? = null,
)

/** A stretch of months in one country, from [from] through [through] (yyyy-MM), or still going when [through] is null. */
data class JurisdictionPeriod(
    val id: String,
    val kind: PeriodKind,
    val region: Region,
    val from: String,
    val through: String? = null,
    val marks: MoveMarks = MoveMarks(),
) {
    val isCurrent: Boolean get() = through == null

    /** This period open again when [moveId] is the move that ended it; any other period as it is. */
    fun reopenedIfEndedBy(moveId: String?): JurisdictionPeriod =
        if (moveId != null && marks.ended == moveId) copy(through = null, marks = marks.copy(ended = null)) else this

    fun covers(month: String): Boolean = month >= from && (through == null || month <= through)

    fun toJson(): JsonObject =
        jsonOf(
            "kind" to JsonPrimitive(kind.name),
            "region" to JsonPrimitive(region.name),
            "from" to JsonPrimitive(from),
            "through" to through.json(),
            "createdByMove" to marks.created.json(),
            "endedByMove" to marks.ended.json(),
        )

    companion object {
        const val TYPE = "profile.jurisdiction_period"

        fun fromJson(
            id: String,
            body: JsonObject,
        ): JurisdictionPeriod? {
            val kind = PeriodKind.entries.firstOrNull { it.name == body.text("kind") } ?: return null
            val region = Region.entries.firstOrNull { it.name == body.text("region") } ?: return null
            val from = body.text("from") ?: return null
            val marks = MoveMarks(body.text("createdByMove"), body.text("endedByMove"))
            return JurisdictionPeriod(id, kind, region, from, body.text("through"), marks)
        }
    }
}

/** One thing to look at after a move. Nothing here changes an account; each step is for the person to decide. */
sealed interface RelocationStep {
    /** A plan set up for the old country that you still own; whether you can keep paying in depends on its rules. */
    data class ReviewContributions(
        val planId: String,
    ) : RelocationStep

    /** A plan run by an employer in the old country; contributions usually stop when that job ends, the balance stays. */
    data class EmployerPlanEnds(
        val planId: String,
    ) : RelocationStep

    /** A plan in the new country that isn't set up yet. */
    data class ConsiderPlan(
        val planId: String,
    ) : RelocationStep

    /** The year of the move usually counts in both countries' tax years. */
    data class SplitTaxYear(
        val from: Region,
        val to: Region,
    ) : RelocationStep

    /** Accounts opened in the new country keep their own currency; null when the country isn't known, such as another EU country. */
    data class NewCurrency(
        val currency: String?,
    ) : RelocationStep
}

object JurisdictionTimeline {
    private val employerPlans =
        setOf(
            "us-401k",
            "us-457b",
            "us-health-fsa",
            "us-dependent-care-fsa",
            "in-epf",
            "in-eps",
            "in-vpf",
            "ca-group-rrsp",
            "ca-rpp",
            "ca-dpsp",
            "uk-workplace-pension",
            "au-super-concessional",
            "eu-occupational-pension",
        )
    private val currencies =
        mapOf(
            Region.US to "USD",
            Region.CA to "CAD",
            Region.UK to "GBP",
            Region.BR to "BRL",
            Region.NZ to "NZD",
            Region.IN to "INR",
            Region.AU to "AUD",
            Region.DE to "EUR",
            Region.NL to "EUR",
            Region.CZ to "CZK",
            Region.DK to "DKK",
            Region.HU to "HUF",
            Region.PL to "PLN",
            Region.RO to "RON",
            Region.SE to "SEK",
        )

    fun currencyOf(region: Region): String? = currencies[region]

    /** Countries [kind] periods cover in [month]. */
    fun regionsIn(
        periods: List<JurisdictionPeriod>,
        kind: PeriodKind,
        month: String,
    ): List<Region> = periods.filter { it.kind == kind && it.covers(month) }.map { it.region }.distinct()

    /** Where the plans of the countries you live in come from in [month]; EU members outside the euro use the EU's. */
    fun planRegionsLivedIn(
        periods: List<JurisdictionPeriod>,
        month: String,
    ): List<Region> = regionsIn(periods, PeriodKind.RESIDENCE, month).map { it.planRegion }.distinct()

    /** Whether you live somewhere in [month] that [planRegion]'s plans don't belong to; false when no residence is recorded. */
    fun livesOutside(
        periods: List<JurisdictionPeriod>,
        planRegion: Region,
        month: String,
    ): Boolean = planRegionsLivedIn(periods, month).let { it.isNotEmpty() && planRegion !in it }

    /** The countries planning covers, by name, once [region] is added; EU members outside the euro add the EU. */
    fun regionsWith(
        regions: List<String>,
        region: Region,
    ): List<String> = (regions + region.planRegion.name).distinct()

    /** Periods of the same kind in different countries that share a month, such as two tax residences at once. */
    fun overlaps(periods: List<JurisdictionPeriod>): List<Pair<JurisdictionPeriod, JurisdictionPeriod>> =
        periods.sortedBy { it.from }.let { sorted ->
            sorted.flatMapIndexed { index, first ->
                sorted
                    .drop(index + 1)
                    .filter { second ->
                        second.kind == first.kind && second.region != first.region && first.covers(second.from)
                    }.map { first to it }
            }
        }

    /**
     * The periods to save for a move to [to] starting [month]: where you live now ends the month before, and a new
     * residence starts. With [newJob], current employment ends too and a new one starts. Tax residence is never
     * changed for you, since it's a claim only you can make. Everything the move adds or ends carries [moveId], so it can
     * be taken back exactly and nothing else is touched.
     */
    fun move(
        periods: List<JurisdictionPeriod>,
        to: Region,
        month: String,
        newJob: Boolean,
        moveId: String,
        newId: () -> String,
    ): List<JurisdictionPeriod> {
        val before = SpendingInsights.shiftMonth(month, -1)
        val kinds = if (newJob) listOf(PeriodKind.RESIDENCE, PeriodKind.EMPLOYMENT) else listOf(PeriodKind.RESIDENCE)
        return kinds.flatMap { kind ->
            val ended =
                periods.filter { it.kind == kind && it.isCurrent && it.region != to }.map {
                    it.copy(through = maxOf(before, it.from), marks = it.marks.copy(ended = moveId))
                }
            val alreadyThere = periods.any { it.kind == kind && it.isCurrent && it.region == to }
            ended +
                if (alreadyThere) emptyList() else listOf(JurisdictionPeriod(newId(), kind, to, month, marks = MoveMarks(created = moveId)))
        }
    }

    /** The residence a saved move adds after [month]: the latest that starts later and still carries its move's mark. */
    fun plannedMove(
        periods: List<JurisdictionPeriod>,
        month: String,
    ): JurisdictionPeriod? =
        periods.filter { it.kind == PeriodKind.RESIDENCE && it.marks.created != null && it.from > month }.maxByOrNull { it.from }

    /** The periods saving the move to [planned] added: its residence and, with a new job, its employment. */
    fun addedByMove(
        periods: List<JurisdictionPeriod>,
        planned: JurisdictionPeriod,
    ): List<JurisdictionPeriod> = periods.filter { planned.marks.created != null && it.marks.created == planned.marks.created }

    /** The periods left once the move to [planned] is taken back: what it added is gone, what it ended is open again. */
    fun withoutMove(
        periods: List<JurisdictionPeriod>,
        planned: JurisdictionPeriod,
    ): List<JurisdictionPeriod> =
        periods
            .filterNot { it in addedByMove(periods, planned) }
            .map { it.reopenedIfEndedBy(planned.marks.created) }

    /** What to look at when moving from [from] to [to], given the plans set up so far. */
    fun review(
        from: Region?,
        to: Region,
        setUpPlanIds: Set<String>,
    ): List<RelocationStep> {
        val plansIn = to.planRegion
        val newEuCountry = from != null && from != to && from.isEuMember && plansIn == Region.EU
        val old =
            setUpPlanIds
                .mapNotNull(RetirementPlans::byId)
                .filter { it.region != plansIn || (newEuCountry && it.id in employerPlans) }
                .map { if (it.id in employerPlans) RelocationStep.EmployerPlanEnds(it.id) else RelocationStep.ReviewContributions(it.id) }
        val new =
            RetirementPlans
                .forRegion(plansIn)
                .filter { it.id !in setUpPlanIds && !it.advanced }
                .map { RelocationStep.ConsiderPlan(it.id) }
        val tax = if (from != null && from != to) listOf(RelocationStep.SplitTaxYear(from, to)) else emptyList()
        val currency = currencyOf(to)
        val newCurrency =
            when {
                currency == null -> from != to
                from == null -> true
                else -> currency != currencyOf(from)
            }
        return old + new + tax + if (newCurrency) listOf(RelocationStep.NewCurrency(currency)) else emptyList()
    }
}
