package app.tandemforactual.ui.feature.insights

import app.tandemforactual.ui.core.format.DecimalSeparators
import app.tandemforactual.ui.core.format.formatGroupedNumber

/** Whether the year ends in summer in [region]. Equatorial and unknown regions don't. */
internal fun yearReviewIsSouthern(region: String?): Boolean = region?.uppercase() in SOUTHERN_REGIONS

/** Whether [region] gives everyday heights in feet. */
internal fun yearReviewUsesFeet(region: String?): Boolean = region?.uppercase() in FEET_REGIONS

/** [centimetres] as a number of feet or metres with one decimal, without the unit. */
internal fun yearReviewHeightNumber(
    centimetres: Long,
    feet: Boolean,
    separators: DecimalSeparators,
): String {
    val tenths =
        if (feet) {
            (centimetres * TENTHS_SCALE + HUNDREDTHS_CM_PER_FOOT / 2) / HUNDREDTHS_CM_PER_FOOT
        } else {
            (centimetres + CM_PER_TENTH_METRE / 2) / CM_PER_TENTH_METRE
        }
    return formatGroupedNumber(tenths * HUNDREDTHS_PER_TENTH, 1, separators)
}

private val SOUTHERN_REGIONS =
    setOf(
        "AR",
        "AU",
        "BO",
        "BR",
        "BW",
        "CL",
        "FJ",
        "FK",
        "LS",
        "MG",
        "MU",
        "MW",
        "MZ",
        "NA",
        "NC",
        "NZ",
        "PE",
        "PF",
        "PY",
        "RE",
        "SZ",
        "TO",
        "UY",
        "ZA",
        "ZM",
        "ZW",
    )
private val FEET_REGIONS = setOf("AS", "CA", "GB", "GU", "LR", "MM", "MP", "PR", "US", "VI")

// A foot is 30.48 cm; scaled by 100 the division stays in whole numbers.
private const val TENTHS_SCALE = 1_000L
private const val HUNDREDTHS_CM_PER_FOOT = 3_048L
private const val CM_PER_TENTH_METRE = 10L
private const val HUNDREDTHS_PER_TENTH = 10L
