package app.tandemforactual.data.regions

/** Where a provider or rule set applies. [GLOBAL] is for features that work the same everywhere. */
enum class Region {
    GLOBAL,
    US,
    CA,
    EU,
    UK,
    BR,
    NZ,
    IN,
    AU,
    DE,
    NL,
    CZ,
    DK,
    HU,
    PL,
    RO,
    SE,
    ;

    /** Where this country's plans and public pension come from: EU members outside the euro area use the EU's. */
    val planRegion: Region get() = if (this in euOutsideEuro) EU else this

    /** Whether this is the EU or one of its member countries. */
    val isEuMember: Boolean get() = planRegion == EU || this == DE || this == NL
}

private val euOutsideEuro = setOf(Region.CZ, Region.DK, Region.HU, Region.PL, Region.RO, Region.SE)
