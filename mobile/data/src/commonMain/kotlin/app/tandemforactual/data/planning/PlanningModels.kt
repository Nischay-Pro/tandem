package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.global.retirement.LimitChange
import app.tandemforactual.data.regions.global.retirement.MaritalStatus
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.us.retirement.k401.EmployerMatch
import app.tandemforactual.data.regions.us.retirement.k401.MatchBand
import app.tandemforactual.data.regions.us.retirement.k401.MatchTier
import app.tandemforactual.data.regions.us.retirement.k401.Vesting
import app.tandemforactual.data.regions.us.retirement.k401.VestingStep
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Where a value came from. Planning never fills a missing value with a guess. */
enum class Provenance { USER_SUPPLIED, UNKNOWN }

/** Something being saved for. Progress comes from a linked Actual category or account balance when one is set. */
data class SavingsGoal(
    val id: String,
    val name: String,
    val targetMinor: Long,
    val currency: String,
    val targetDate: String? = null,
    val categoryId: String? = null,
    val accountId: String? = null,
    /** False keeps the goal on this device instead of sharing it with everyone on the budget. */
    val shared: Boolean = true,
) {
    fun toJson(): JsonObject =
        jsonOf(
            PRIVATE to privateFlag(shared),
            "name" to JsonPrimitive(name),
            "targetMinor" to JsonPrimitive(targetMinor),
            "currency" to JsonPrimitive(currency),
            "targetDate" to targetDate.json(),
            "categoryId" to categoryId.json(),
            "accountId" to accountId.json(),
        )

    companion object {
        const val TYPE = "planning.savings_goal"

        fun fromJson(
            id: String,
            body: JsonObject,
        ) = SavingsGoal(
            id = id,
            name = body.text("name").orEmpty(),
            targetMinor = body.long("targetMinor") ?: 0,
            currency = body.text("currency").orEmpty(),
            targetDate = body.text("targetDate"),
            categoryId = body.text("categoryId"),
            accountId = body.text("accountId"),
            shared = !isPrivate(body),
        )
    }
}

/** What an account with a negative balance is: a revolving card, an installment loan, or not a debt at all. */
enum class DebtKind { UNSPECIFIED, CARD, LOAN, NOT_DEBT }

/**
 * A debt account's terms as the person entered them. An unknown APR or minimum stays unknown, so estimates are only
 * made from what was actually supplied.
 */
data class DebtTerms(
    val id: String,
    val accountId: String,
    val aprBasisPoints: Int? = null,
    val minimumPaymentMinor: Long? = null,
    val dueDay: Int? = null,
    val promoAprBasisPoints: Int? = null,
    val promoEndsOn: String? = null,
    val kind: DebtKind = DebtKind.UNSPECIFIED,
    /** A card whose full statement balance is paid each month, so it never carries interest. */
    val paysInFull: Boolean = false,
    val shared: Boolean = true,
    /** The day of the month a card's statement closes. */
    val statementCloseDay: Int? = null,
    val creditLimitMinor: Long? = null,
    /** The card's own budget category for carried debt, as Actual's credit card guide sets up. */
    val debtCategoryId: String? = null,
) {
    val aprProvenance: Provenance get() = if (aprBasisPoints == null) Provenance.UNKNOWN else Provenance.USER_SUPPLIED

    fun toJson(): JsonObject =
        jsonOf(
            "accountId" to JsonPrimitive(accountId),
            "aprBasisPoints" to aprBasisPoints.json(),
            "minimumPaymentMinor" to minimumPaymentMinor.json(),
            "dueDay" to dueDay.json(),
            "promoAprBasisPoints" to promoAprBasisPoints.json(),
            "promoEndsOn" to promoEndsOn.json(),
            "kind" to (if (kind == DebtKind.UNSPECIFIED) JsonNull else JsonPrimitive(kind.name)),
            "paysInFull" to (if (paysInFull) JsonPrimitive(true) else JsonNull),
            "statementCloseDay" to statementCloseDay.json(),
            "creditLimitMinor" to creditLimitMinor.json(),
            "debtCategoryId" to debtCategoryId.json(),
            PRIVATE to privateFlag(shared),
        )

    companion object {
        const val TYPE = "planning.debt_terms"

        fun fromJson(
            id: String,
            body: JsonObject,
        ) = DebtTerms(
            id = id,
            accountId = body.text("accountId").orEmpty(),
            aprBasisPoints = body.int("aprBasisPoints"),
            minimumPaymentMinor = body.long("minimumPaymentMinor"),
            dueDay = body.int("dueDay"),
            promoAprBasisPoints = body.int("promoAprBasisPoints"),
            promoEndsOn = body.text("promoEndsOn"),
            kind = DebtKind.entries.firstOrNull { it.name == body.text("kind") } ?: DebtKind.UNSPECIFIED,
            paysInFull = body.text("paysInFull") == "true",
            shared = !isPrivate(body),
            statementCloseDay = body.int("statementCloseDay"),
            creditLimitMinor = body.long("creditLimitMinor"),
            debtCategoryId = body.text("debtCategoryId"),
        )
    }
}

/** Planning choices that apply to the whole budget, such as which countries' accounts and rules to use. */
data class PlanningSettings(
    val regions: List<String> = emptyList(),
    /** Budget checkup findings marked as fine, as `KIND:id`. */
    val ignoredChecks: List<String> = emptyList(),
) {
    fun toJson(): JsonObject =
        jsonOf(
            "regions" to JsonArray(regions.map(::JsonPrimitive)),
            "ignoredChecks" to (ignoredChecks.takeIf { it.isNotEmpty() }?.let { JsonArray(it.map(::JsonPrimitive)) } ?: JsonNull),
        )

    companion object {
        const val TYPE = "planning.settings"
        const val ID = "settings"

        fun fromJson(body: JsonObject) =
            PlanningSettings(
                (body["regions"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
                (body["ignoredChecks"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
            )
    }
}

/**
 * One budget checkup finding marked as fine, keyed `KIND:id`. Each is its own record, so devices marking different
 * findings never overwrite each other; older budgets also list them in [PlanningSettings.ignoredChecks].
 */
object IgnoredCheck {
    const val TYPE = "planning.ignored_check"

    fun id(key: String) = "check:$key"

    fun toJson(key: String): JsonObject = jsonOf("key" to JsonPrimitive(key))

    fun fromJson(body: JsonObject): String? = body.text("key")?.takeIf { it.isNotBlank() }
}

/** Money someone owes back for a purchase, keyed by the Actual transaction it came from. */
data class Reimbursement(
    val transactionId: String,
    val amountMinor: Long,
    val from: String? = null,
    val description: String? = null,
    val date: String? = null,
    val receivedOn: String? = null,
    /** The last day to file the claim, as with an FSA's run-out period. */
    val claimBy: String? = null,
) {
    val received get() = receivedOn != null

    /** Pending with a deadline on or before [date]. */
    fun claimDueBy(date: String): Boolean = !received && claimBy != null && claimBy <= date

    fun toJson(): JsonObject =
        jsonOf(
            "amountMinor" to JsonPrimitive(amountMinor),
            "from" to from.json(),
            "description" to description.json(),
            "date" to date.json(),
            "receivedOn" to receivedOn.json(),
            "claimBy" to claimBy.json(),
        )

    companion object {
        const val TYPE = "planning.reimbursement"

        fun fromJson(
            transactionId: String,
            body: JsonObject,
        ) = Reimbursement(
            transactionId = transactionId,
            amountMinor = body.long("amountMinor") ?: 0,
            from = body.text("from"),
            description = body.text("description"),
            date = body.text("date"),
            receivedOn = body.text("receivedOn"),
            claimBy = body.text("claimBy"),
        )

        /** Plans that pay back expenses through claims. */
        val claimPlans = listOf("us-health-fsa", "us-dependent-care-fsa", "us-hsa")

        /** The usual claim deadline for an expense on [date]: an FSA's run-out ends March 31 of the next year; an HSA has none. */
        fun claimDeadline(
            planId: String,
            date: String,
        ): String? = if (planId == "us-hsa") null else "${date.take(4).toInt() + 1}-03-31"
    }
}

/** What a person expects from a public pension: a monthly amount in today's money if it starts at [startAge]. */
data class PensionEstimate(
    val pensionId: String,
    val monthlyMinor: Long,
    val startAge: Int,
) {
    fun toJson(): JsonObject = jsonOf("monthlyMinor" to JsonPrimitive(monthlyMinor), "startAge" to JsonPrimitive(startAge))

    companion object {
        const val TYPE = "planning.pension_estimate"

        fun fromJson(
            pensionId: String,
            body: JsonObject,
        ): PensionEstimate? {
            val monthly = body.long("monthlyMinor") ?: return null
            val age = body.int("startAge") ?: return null
            return PensionEstimate(pensionId, monthly, age)
        }
    }
}

/** The currency an Actual account holds. Actual has no per-account currency, so Tandem keeps it as planning data. */
data class AccountCurrency(
    val accountId: String,
    val currency: String,
) {
    val id: String get() = "currency:$accountId"

    fun toJson(): JsonObject = jsonOf("accountId" to JsonPrimitive(accountId), "currency" to JsonPrimitive(currency))

    companion object {
        const val TYPE = "planning.account_currency"

        fun fromJson(body: JsonObject) = AccountCurrency(body.text("accountId").orEmpty(), body.text("currency").orEmpty())
    }
}

/**
 * One exchange rate: one [from] is worth [rate] of [to], as of [asOf]. Each date is its own record; [recordId] is set
 * only for a record stored under an older id, such as the undated `fx:FROM:TO`. [source] names the service a fetched
 * rate came from and is null for a rate the person entered.
 */
data class ExchangeRate(
    val from: String,
    val to: String,
    val rate: String,
    val asOf: String,
    val recordId: String? = null,
    val source: String? = null,
) {
    val id: String get() = recordId ?: "fx:$from:$to:$asOf"

    val value: Double? get() = rate.toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }

    val fetched: Boolean get() = source != null

    fun toJson(): JsonObject =
        jsonOf(
            "from" to JsonPrimitive(from),
            "to" to JsonPrimitive(to),
            "rate" to JsonPrimitive(rate),
            "asOf" to JsonPrimitive(asOf),
            "source" to source.json(),
        )

    companion object {
        const val TYPE = "planning.exchange_rate"

        fun fromJson(body: JsonObject) =
            ExchangeRate(
                body.text("from").orEmpty(),
                body.text("to").orEmpty(),
                body.text("rate").orEmpty(),
                body.text("asOf").orEmpty(),
                source = body.text("source"),
            )

        fun fromJson(
            recordId: String,
            body: JsonObject,
        ): ExchangeRate = fromJson(body).let { if (it.id == recordId) it else it.copy(recordId = recordId) }
    }
}

/** A name for one device's changes, so change history can say who made an edit. Shared with the household. */
data class DeviceName(
    val node: String,
    val name: String,
) {
    val id: String get() = "device:$node"

    fun toJson(): JsonObject = jsonOf("node" to JsonPrimitive(node), "name" to JsonPrimitive(name))

    companion object {
        const val TYPE = "planning.device_name"

        fun fromJson(body: JsonObject) = DeviceName(body.text("node").orEmpty(), body.text("name").orEmpty())
    }
}

/** What the person entered for one retirement plan; the plan's limits come from its region pack. */
data class RetirementProfile(
    val planId: String,
    /** The Actual accounts this plan's money sits in, such as two TFSAs at different banks; contributions are read from their deposits. */
    val accountIds: List<String> = emptyList(),
    /** Catch-ups go by the age reached during a plan year, so the birth year is all that's kept. */
    val birthYear: Int? = null,
    val family: Boolean = false,
    val contributedMinor: Long = 0,
    val year: Int? = null,
    val salaryMinor: Long? = null,
    val contributionBasisPoints: Int? = null,
    val match: EmployerMatch? = null,
    /** Limits entered by hand, by year, for when the rules change before Tandem's published figures do. */
    val limitOverrides: Map<Int, Long> = emptyMap(),
    /** Figures from each notice of assessment, by the tax year whose RRSP room they set. */
    val rrspInputs: Map<Int, RrspInputs> = emptyMap(),
    /** Room CRA showed for a year, which TFSA and FHSA room is carried forward from, or unused super cap from myGov. */
    val roomStart: RoomStart? = null,
    /** What went into FHSAs, RRSP transfers included, before the year given, toward the $40,000 lifetime limit. */
    val fhsaContributedBefore: RoomStart? = null,
    /** The year the first FHSA was opened, which room starts from even when nothing went in that year. */
    val fhsaOpenedYear: Int? = null,
    /** Total super balance at the end of 30 June of the year given, entered by hand; used over the linked accounts' balance. */
    val superBalance: RoomStart? = null,
    /** Personal super contributions you claim as a tax deduction, from your notices of intent, by financial year. */
    val deductionClaims: Map<Int, Long> = emptyMap(),
    /** A UK pension's taper, MPAA and relief method. */
    val ukAllowance: UkAllowanceInputs? = null,
    /** An age saved by an older version, before birth years; [legacyAgeYear] is the year it was saved, when known. */
    val legacyAge: Int? = null,
    val legacyAgeYear: Int? = null,
    /** Your part of a family limit shared with a spouse, in percent; half when not entered. */
    val familySharePercent: Int? = null,
) {
    /** The age reached during [year], or null when not entered. */
    fun ageIn(year: Int): Int? = birthYear?.let { year - it } ?: legacyAge?.let { age -> legacyAgeYear?.let { age + year - it } ?: age }

    /** True when the age came from an older version and its birth year should be confirmed. */
    val needsBirthYear: Boolean get() = birthYear == null && legacyAge != null

    /** A best guess at the birth year for prefilling, from the age an older version saved. */
    fun estimatedBirthYear(currentYear: Int): Int? = birthYear ?: legacyAge?.let { (legacyAgeYear ?: currentYear) - it }

    /** The year's limit: the one entered by hand, or the plan's published one with catch-ups and marital [status] applied. */
    fun allowance(
        plan: RetirementPlan,
        year: Int,
        status: MaritalStatus? = null,
    ): Long = limitOverrides[year] ?: publishedAllowance(plan, year, status)

    /** The plan's published limit for the year with catch-ups and marital [status] applied, ignoring one entered by hand. */
    fun publishedAllowance(
        plan: RetirementPlan,
        year: Int,
        status: MaritalStatus?,
    ): Long = plan.allowance(year, ageIn(year), family, status, sharePercent)

    /** How marital [status] changes the year's published limit; null when it doesn't. */
    fun limitChange(
        plan: RetirementPlan,
        year: Int,
        status: MaritalStatus?,
    ): LimitChange? = plan.limitChange(year, family, status, sharePercent)

    /** Your part of a family limit shared with a spouse, in percent. */
    val sharePercent: Int get() = familySharePercent ?: RetirementPlan.EVEN_SHARE

    /** [year]'s RRSP room worked out from its notice figures, or null when they aren't entered. */
    fun rrspRoom(year: Int): Long? =
        rrspInputs[year]?.let { Rrsp.personalRoom(year, it.earnedIncomeMinor, it.pensionAdjustmentMinor, it.carryForwardMinor) }

    fun toJson(): JsonObject =
        jsonOf(
            "accountIds" to JsonArray(accountIds.map(::JsonPrimitive)),
            "birthYear" to birthYear.json(),
            "age" to (if (birthYear == null) legacyAge else null).json(),
            "ageYear" to (if (birthYear == null && legacyAge != null) legacyAgeYear else null).json(),
            "family" to JsonPrimitive(family),
            "familySharePercent" to familySharePercent.json(),
            "contributedMinor" to JsonPrimitive(contributedMinor),
            "year" to year.json(),
            "salaryMinor" to salaryMinor.json(),
            "contributionBasisPoints" to contributionBasisPoints.json(),
            "match" to (match?.let(::matchJson) ?: JsonNull),
            "limitOverrides" to yearAmounts(limitOverrides),
            "rrsp" to
                if (rrspInputs.isEmpty()) {
                    JsonNull
                } else {
                    JsonObject(rrspInputs.entries.associate { (y, inputs) -> y.toString() to inputs.toJson() })
                },
            "roomStart" to (roomStart?.toJson() ?: JsonNull),
            "fhsaContributedBefore" to (fhsaContributedBefore?.toJson() ?: JsonNull),
            "fhsaOpenedYear" to fhsaOpenedYear.json(),
            "superBalance" to (superBalance?.toJson() ?: JsonNull),
            "deductionClaims" to yearAmounts(deductionClaims),
            "ukAllowance" to (ukAllowance?.toJson() ?: JsonNull),
        )

    companion object {
        const val TYPE = "planning.retirement"

        /** [savedYear] is the year the record was last written here, which dates an age saved before birth years. */
        fun fromJson(
            planId: String,
            body: JsonObject,
            savedYear: Int? = null,
        ): RetirementProfile {
            val birthYear = body.int("birthYear")
            val legacyAge = body.int("age").takeIf { birthYear == null }
            return RetirementProfile(
                planId = planId,
                accountIds =
                    (body["accountIds"] as? JsonArray)
                        .orEmpty()
                        .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank) }
                        .distinct(),
                birthYear = birthYear,
                family = body.text("family") == "true",
                familySharePercent = body.int("familySharePercent")?.coerceIn(0, 100),
                contributedMinor = body.long("contributedMinor") ?: 0,
                year = body.int("year"),
                salaryMinor = body.long("salaryMinor"),
                contributionBasisPoints = body.int("contributionBasisPoints"),
                match = (body["match"] as? JsonObject)?.let(::matchFrom),
                limitOverrides = yearAmounts(body["limitOverrides"]),
                rrspInputs =
                    (body["rrsp"] as? JsonObject)
                        ?.entries
                        ?.mapNotNull { (year, value) ->
                            year.toIntOrNull()?.let { y -> (value as? JsonObject)?.let(RrspInputs::fromJson)?.let { y to it } }
                        }?.toMap()
                        .orEmpty(),
                roomStart = (body["roomStart"] as? JsonObject)?.let(RoomStart::fromJson),
                fhsaContributedBefore = (body["fhsaContributedBefore"] as? JsonObject)?.let(RoomStart::fromJson),
                fhsaOpenedYear = body.int("fhsaOpenedYear"),
                superBalance = (body["superBalance"] as? JsonObject)?.let(RoomStart::fromJson),
                deductionClaims = yearAmounts(body["deductionClaims"]),
                ukAllowance = (body["ukAllowance"] as? JsonObject)?.let(UkAllowanceInputs::fromJson),
                legacyAge = legacyAge,
                legacyAgeYear = (body.int("ageYear") ?: savedYear).takeIf { legacyAge != null },
            )
        }
    }
}

/** Amounts by year as a JSON object keyed by year, or null when there are none. */
private fun yearAmounts(amounts: Map<Int, Long>): JsonElement =
    if (amounts.isEmpty()) JsonNull else JsonObject(amounts.entries.associate { (y, v) -> y.toString() to JsonPrimitive(v) })

/** Amounts by year read back from [yearAmounts], skipping entries that aren't a year and a whole number. */
private fun yearAmounts(json: JsonElement?): Map<Int, Long> =
    (json as? JsonObject)
        ?.entries
        ?.mapNotNull { (year, value) -> year.toIntOrNull()?.let { y -> (value as? JsonPrimitive)?.longOrNull?.let { y to it } } }
        ?.toMap()
        .orEmpty()

/** The contribution room CRA showed for [year], from My Account or a notice of assessment. */
data class RoomStart(
    val year: Int,
    val amountMinor: Long,
) {
    fun toJson(): JsonObject = jsonOf("year" to JsonPrimitive(year), "amountMinor" to JsonPrimitive(amountMinor))

    companion object {
        fun fromJson(body: JsonObject): RoomStart? = body.int("year")?.let { y -> body.long("amountMinor")?.let { RoomStart(y, it) } }
    }
}

/** The figures from a notice of assessment that set the next year's RRSP room. */
data class RrspInputs(
    val earnedIncomeMinor: Long,
    val pensionAdjustmentMinor: Long = 0,
    val carryForwardMinor: Long = 0,
) {
    fun toJson(): JsonObject =
        jsonOf(
            "earnedIncomeMinor" to JsonPrimitive(earnedIncomeMinor),
            "pensionAdjustmentMinor" to JsonPrimitive(pensionAdjustmentMinor),
            "carryForwardMinor" to JsonPrimitive(carryForwardMinor),
        )

    companion object {
        fun fromJson(body: JsonObject): RrspInputs? =
            body.long("earnedIncomeMinor")?.let {
                RrspInputs(it, body.long("pensionAdjustmentMinor") ?: 0, body.long("carryForwardMinor") ?: 0)
            }
    }
}

/** A payment message format the user wrote: a regular expression with named groups, and a message it must read. */
data class CustomPaymentFormat(
    val id: String,
    val name: String,
    val pattern: String,
    val sample: String,
) {
    fun toJson(): JsonObject = jsonOf("name" to JsonPrimitive(name), "pattern" to JsonPrimitive(pattern), "sample" to JsonPrimitive(sample))

    companion object {
        const val TYPE = "planning.payment_format"

        fun fromJson(
            id: String,
            body: JsonObject,
        ) = CustomPaymentFormat(id, body.text("name").orEmpty(), body.text("pattern").orEmpty(), body.text("sample").orEmpty())
    }
}

/** One saved filter on the Activity search, kept as the field's name so new fields never break older records. */
data class SavedSearchFilter(
    val field: String,
    val value: String,
    val label: String,
)

/** A named Activity search: the typed text plus its filters. */
data class SavedSearch(
    val id: String,
    val name: String,
    val query: String = "",
    val filters: List<SavedSearchFilter> = emptyList(),
) {
    fun toJson(): JsonObject =
        jsonOf(
            "name" to JsonPrimitive(name),
            "query" to JsonPrimitive(query),
            "filters" to
                JsonArray(
                    filters.map {
                        jsonOf("field" to JsonPrimitive(it.field), "value" to JsonPrimitive(it.value), "label" to JsonPrimitive(it.label))
                    },
                ),
        )

    companion object {
        const val TYPE = "planning.saved_search"

        fun fromJson(
            id: String,
            body: JsonObject,
        ) = SavedSearch(
            id = id,
            name = body.text("name").orEmpty(),
            query = body.text("query").orEmpty(),
            filters =
                (body["filters"] as? JsonArray).orEmpty().mapNotNull { element ->
                    val filter = element as? JsonObject ?: return@mapNotNull null
                    val field = filter.text("field") ?: return@mapNotNull null
                    SavedSearchFilter(field, filter.text("value").orEmpty(), filter.text("label").orEmpty())
                },
        )
    }
}

private fun matchJson(match: EmployerMatch): JsonObject =
    jsonOf(
        "capMinor" to match.capMinor.json(),
        "vesting" to
            if (match.vesting == Vesting.IMMEDIATE) {
                JsonNull
            } else {
                JsonArray(match.vesting.steps.map { jsonOf("years" to JsonPrimitive(it.years), "share" to JsonPrimitive(it.basisPoints)) })
            },
        "joinedYear" to match.joinedYear.json(),
        "joinedMonth" to match.joinedMonth.json(),
        "tiers" to
            JsonArray(
                match.tiers.map { tier ->
                    jsonOf(
                        "rate" to JsonPrimitive(tier.rateBasisPoints),
                        "band" to JsonPrimitive(tier.band.name),
                        "size" to JsonPrimitive(tier.size),
                    )
                },
            ),
    )

private fun matchFrom(body: JsonObject): EmployerMatch =
    EmployerMatch(
        (body["tiers"] as? JsonArray).orEmpty().mapNotNull { element ->
            val tier = element as? JsonObject ?: return@mapNotNull null
            val band = MatchBand.entries.firstOrNull { it.name == tier.text("band") } ?: return@mapNotNull null
            MatchTier(tier.int("rate") ?: 0, band, tier.long("size") ?: 0)
        },
        body.long("capMinor"),
        Vesting(
            (body["vesting"] as? JsonArray).orEmpty().mapNotNull { element ->
                val step = element as? JsonObject ?: return@mapNotNull null
                VestingStep(step.int("years") ?: return@mapNotNull null, step.int("share") ?: return@mapNotNull null)
            },
        ),
        body.int("joinedYear"),
        body.int("joinedMonth")?.takeIf { it in 1..12 },
    )

/** The body field that keeps a planning record on this device; [PlanningSync] never uploads such records. */
const val PRIVATE = "private"

fun isPrivate(body: JsonObject): Boolean = (body[PRIVATE] as? JsonPrimitive)?.contentOrNull == "true"

private fun privateFlag(shared: Boolean): JsonElement = if (shared) JsonNull else JsonPrimitive(true)

internal fun jsonOf(vararg pairs: Pair<String, JsonElement>) = JsonObject(pairs.filter { it.second != JsonNull }.toMap())

internal fun String?.json(): JsonElement = this?.let(::JsonPrimitive) ?: JsonNull

internal fun Number?.json(): JsonElement = this?.let(::JsonPrimitive) ?: JsonNull

internal fun JsonObject.text(name: String) = (this[name] as? JsonPrimitive)?.contentOrNull

internal fun JsonObject.long(name: String) = (this[name] as? JsonPrimitive)?.longOrNull

internal fun JsonObject.int(name: String) = this[name]?.jsonPrimitive?.intOrNull
