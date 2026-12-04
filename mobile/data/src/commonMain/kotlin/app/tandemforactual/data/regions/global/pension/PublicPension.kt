package app.tandemforactual.data.regions.global.pension

import app.tandemforactual.data.regions.Region

/** A government pension a person may draw later: income to expect, not money they hold. Ages are when it can start. */
data class PublicPension(
    val id: String,
    val displayName: String,
    val region: Region,
    val currency: String,
    val earliestAge: Int,
    val standardAge: Int,
    val latestAge: Int,
) {
    /** The ages worth comparing: earliest, standard and latest start. */
    val startAges: List<Int> get() = listOf(earliestAge, standardAge, latestAge).distinct()
}

/** Every public pension Tandem knows. Register new ones here. */
object PublicPensions {
    val all: List<PublicPension> =
        listOf(
            PublicPension(
                "us-social-security",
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
        )

    fun byId(id: String): PublicPension? = all.firstOrNull { it.id == id }

    fun forRegions(regions: Collection<Region>): List<PublicPension> = all.filter { it.region in regions }
}
