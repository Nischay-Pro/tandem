package app.tandemforactual.data.regions.global.pension

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.au.pension.AuAgePension
import app.tandemforactual.data.regions.uk.pension.UkStatePension
import app.tandemforactual.data.regions.us.pension.SocialSecurity

/**
 * A government pension a person may draw later: income to expect, not money they hold. Ages are when it can start; null
 * when they differ too much to offer, as for the generic EU state pension, where the person enters their own. That one
 * also [usesLocalCurrency]: EU members use different currencies, so estimates are in the budget's.
 */
data class PublicPension(
    val id: String,
    val displayName: String,
    val region: Region,
    val currency: String,
    val earliestAge: Int?,
    val standardAge: Int?,
    val latestAge: Int?,
    val usesLocalCurrency: Boolean = false,
) {
    /** The currency estimates are in, where [budgetCurrency] is the budget's. */
    fun currencyIn(budgetCurrency: String): String = if (usesLocalCurrency) budgetCurrency else currency

    /** The ages worth comparing: earliest, standard and latest start. */
    val startAges: List<Int> get() = listOfNotNull(earliestAge, standardAge, latestAge).distinct()

    /**
     * The usual start age for someone born in [birthYear]: Social Security's full retirement age rounded up to a whole year,
     * or UK State Pension age. Otherwise, or without a birth year, [standardAge].
     */
    fun standardAgeFor(birthYear: Int?): Int? =
        when {
            birthYear == null -> standardAge
            id == SocialSecurity.ID -> SocialSecurity.fullAgeYears(birthYear)
            id == UkStatePension.ID -> UkStatePension.age(birthYear)
            else -> standardAge
        }

    /** [startAges] for someone born in [birthYear]; the UK State Pension can't start before State Pension age. */
    fun startAgesFor(birthYear: Int?): List<Int> {
        val standard = standardAgeFor(birthYear)
        val earliest = if (id == UkStatePension.ID && birthYear != null) standard else earliestAge
        return listOfNotNull(earliest, standard, latestAge).distinct()
    }

    /**
     * Whether [age] can be saved as the start: any for a pension that offers [startAges], else an entered age from
     * [MIN_ENTERED_START_AGE] to [MAX_ENTERED_START_AGE].
     */
    fun acceptsStartAge(age: Int): Boolean = startAges.isNotEmpty() || age in MIN_ENTERED_START_AGE..MAX_ENTERED_START_AGE

    companion object {
        /** The earliest early retirement in an EU state: Slovakia for strenuous work, Luxembourg (57) after 40 years. */
        const val MIN_ENTERED_START_AGE = 55

        /** Denmark lets the state pension be deferred up to 10 years, past a pension age rising to 70 by 2040. */
        const val MAX_ENTERED_START_AGE = 80
    }
}

/** Every public pension Tandem knows. Register new ones here. */
object PublicPensions {
    val all: List<PublicPension> =
        listOf(
            PublicPension(
                SocialSecurity.ID,
                "Social Security",
                Region.US,
                "USD",
                62,
                67,
                70,
            ),
            PublicPension(
                "ca-cpp",
                "CPP",
                Region.CA,
                "CAD",
                60,
                65,
                70,
            ),
            PublicPension(
                "ca-qpp",
                "QPP",
                Region.CA,
                "CAD",
                60,
                65,
                72,
            ),
            PublicPension(
                "ca-oas",
                "OAS",
                Region.CA,
                "CAD",
                65,
                65,
                70,
            ),
            PublicPension(
                "in-eps-pension",
                "EPS pension",
                Region.IN,
                "INR",
                50,
                58,
                60,
            ),
            PublicPension(
                UkStatePension.ID,
                "State Pension",
                Region.UK,
                "GBP",
                66,
                67,
                68,
            ),
            PublicPension(
                AuAgePension.ID,
                "Age Pension",
                Region.AU,
                "AUD",
                null,
                67,
                null,
            ),
            PublicPension(
                "de-statutory-pension",
                "Gesetzliche Rente",
                Region.DE,
                "EUR",
                63,
                67,
                null,
            ),
            PublicPension(
                "nl-aow",
                "AOW",
                Region.NL,
                "EUR",
                null,
                67,
                null,
            ),
            PublicPension(
                "eu-state-pension",
                "State pension",
                Region.EU,
                "EUR",
                null,
                null,
                null,
                usesLocalCurrency = true,
            ),
        )

    fun byId(id: String): PublicPension? = all.firstOrNull { it.id == id }

    fun forRegions(regions: Collection<Region>): List<PublicPension> = all.filter { it.region in regions }
}
