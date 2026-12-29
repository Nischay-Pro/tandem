package app.tandemforactual.ui.feature.insights

import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.insights_year_review_coin_australian_dollar
import app.tandemforactual.ui.generated.resources.insights_year_review_coin_danish_krone
import app.tandemforactual.ui.generated.resources.insights_year_review_coin_euro
import app.tandemforactual.ui.generated.resources.insights_year_review_coin_franc
import app.tandemforactual.ui.generated.resources.insights_year_review_coin_koruna
import app.tandemforactual.ui.generated.resources.insights_year_review_coin_loonie
import app.tandemforactual.ui.generated.resources.insights_year_review_coin_new_zealand_dollar
import app.tandemforactual.ui.generated.resources.insights_year_review_coin_norwegian_krone
import app.tandemforactual.ui.generated.resources.insights_year_review_coin_peso
import app.tandemforactual.ui.generated.resources.insights_year_review_coin_pound
import app.tandemforactual.ui.generated.resources.insights_year_review_coin_quarter
import app.tandemforactual.ui.generated.resources.insights_year_review_coin_real
import app.tandemforactual.ui.generated.resources.insights_year_review_coin_rupee
import app.tandemforactual.ui.generated.resources.insights_year_review_coin_singapore_dollar
import app.tandemforactual.ui.generated.resources.insights_year_review_coin_swedish_krona
import app.tandemforactual.ui.generated.resources.insights_year_review_coin_yen
import app.tandemforactual.ui.generated.resources.insights_year_review_coin_zloty
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_atomium
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_berlin_tv_tower
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_big_merino
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_blackpool_tower
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_cn_tower
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_collserola_tower
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_dala_horse
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_danube_tower
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_de_noord
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_eiffel_tower
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_empire_state
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_euromast
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_football_goal
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_gateway_of_india
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_great_belt_bridge
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_hollywood_sign
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_hook_lighthouse
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_jested_tower
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_kelpies
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_lucerne_water_tower
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_matsumoto_castle
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_merlion
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_nasinneula
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_ohakune_carrot
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_old_town_bridge_tower
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_pont_du_gard
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_segovia_aqueduct
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_singapore_flyer
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_sky_tower
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_spire_of_dublin
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_sydney_tower
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_tokyo_skytree
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_torre_del_mangia
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_torre_latinoamericana
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_turning_torso
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_varso_tower
import app.tandemforactual.ui.generated.resources.insights_year_review_landmark_wawel_dragon
import app.tandemforactual.ui.generated.resources.insights_year_review_price_canada
import app.tandemforactual.ui.generated.resources.insights_year_review_price_united_states
import org.jetbrains.compose.resources.StringResource

/**
 * The Costco hot dog combo, the one treat whose price stays put. [priceMinor] is in the hundredths every amount is
 * stored in; [source] says where the price comes from.
 */
internal data class YearReviewLocalTreat(
    val symbol: String,
    val priceMinor: Long,
    val source: StringResource,
)

/** Something local a stack can be measured against. */
internal data class YearReviewLocalLandmark(
    val heightCm: Long,
    val name: StringResource,
    /** Null where there is no drawing: the stack stands alone and the words name it. */
    val silhouette: YearReviewSilhouette? = null,
)

/** One coin of a currency. A measure nothing official gives is left out, and so is what would need it. */
internal data class YearReviewCoin(
    val currencyCode: String,
    val name: StringResource,
    val faceMinor: Long,
    val thicknessMicrometres: Long? = null,
    val weightMilligrams: Long? = null,
)

/** What a country, or the eurozone as a whole, has of its own. Every part is optional. */
internal data class YearReviewRegion(
    val code: String,
    val currencyCode: String,
    val treat: YearReviewLocalTreat? = null,
    val landmarks: List<YearReviewLocalLandmark> = emptyList(),
)

internal data class YearReviewLocals(
    val treat: YearReviewLocalTreat? = null,
    val landmarks: List<YearReviewLocalLandmark> = emptyList(),
) {
    /** The tallest local landmark something [heightCm] high is strictly taller than. */
    fun beatenBy(heightCm: Long): YearReviewLocalLandmark? = landmarks.filter { heightCm > it.heightCm }.maxByOrNull { it.heightCm }
}

internal const val YEAR_REVIEW_EUROZONE = "EUROZONE"
private const val EURO = "EUR"
private const val COSTCO_COMBO_MINOR = 150L

internal val yearReviewEurozoneCountries =
    "AT BE BG CY DE EE ES FI FR GR HR IE IT LT LU LV MT NL PT SI SK".split(" ").toSet()

private fun costcoHotDog(source: StringResource) = YearReviewLocalTreat("$", COSTCO_COMBO_MINOR, source)

/** One coin per currency; a currency without one has no coin fact. */
internal val yearReviewCoins =
    listOf(
        YearReviewCoin(
            "EUR",
            Res.string.insights_year_review_coin_euro,
            faceMinor = 100L,
            thicknessMicrometres = 2_330L,
            weightMilligrams = 7_500L,
        ),
        YearReviewCoin(
            "USD",
            Res.string.insights_year_review_coin_quarter,
            faceMinor = 25L,
            weightMilligrams = 5_670L,
        ),
        YearReviewCoin(
            "CAD",
            Res.string.insights_year_review_coin_loonie,
            faceMinor = 100L,
            thicknessMicrometres = 1_950L,
            weightMilligrams = 6_270L,
        ),
        YearReviewCoin(
            "GBP",
            Res.string.insights_year_review_coin_pound,
            faceMinor = 100L,
            thicknessMicrometres = 2_800L,
            weightMilligrams = 8_750L,
        ),
        YearReviewCoin(
            "AUD",
            Res.string.insights_year_review_coin_australian_dollar,
            faceMinor = 100L,
            weightMilligrams = 9_000L,
        ),
        YearReviewCoin(
            "NZD",
            Res.string.insights_year_review_coin_new_zealand_dollar,
            faceMinor = 100L,
            weightMilligrams = 8_000L,
        ),
        YearReviewCoin(
            "BRL",
            Res.string.insights_year_review_coin_real,
            faceMinor = 100L,
            thicknessMicrometres = 1_950L,
            weightMilligrams = 7_000L,
        ),
        YearReviewCoin(
            "SGD",
            Res.string.insights_year_review_coin_singapore_dollar,
            faceMinor = 100L,
            thicknessMicrometres = 2_500L,
            weightMilligrams = 7_620L,
        ),
        YearReviewCoin(
            "CHF",
            Res.string.insights_year_review_coin_franc,
            faceMinor = 100L,
            thicknessMicrometres = 1_550L,
            weightMilligrams = 4_400L,
        ),
        YearReviewCoin(
            "SEK",
            Res.string.insights_year_review_coin_swedish_krona,
            faceMinor = 100L,
            thicknessMicrometres = 1_790L,
            weightMilligrams = 3_600L,
        ),
        YearReviewCoin(
            "NOK",
            Res.string.insights_year_review_coin_norwegian_krone,
            faceMinor = 100L,
            thicknessMicrometres = 1_700L,
            weightMilligrams = 4_350L,
        ),
        YearReviewCoin(
            "CZK",
            Res.string.insights_year_review_coin_koruna,
            faceMinor = 100L,
            thicknessMicrometres = 1_850L,
            weightMilligrams = 3_600L,
        ),
        YearReviewCoin(
            "JPY",
            Res.string.insights_year_review_coin_yen,
            faceMinor = 10_000L,
            weightMilligrams = 4_800L,
        ),
        YearReviewCoin(
            "INR",
            Res.string.insights_year_review_coin_rupee,
            faceMinor = 100L,
            weightMilligrams = 3_090L,
        ),
        YearReviewCoin(
            "MXN",
            Res.string.insights_year_review_coin_peso,
            faceMinor = 100L,
            weightMilligrams = 3_950L,
        ),
        YearReviewCoin(
            "DKK",
            Res.string.insights_year_review_coin_danish_krone,
            faceMinor = 100L,
            weightMilligrams = 3_600L,
        ),
        YearReviewCoin(
            "PLN",
            Res.string.insights_year_review_coin_zloty,
            faceMinor = 100L,
            weightMilligrams = 5_000L,
        ),
    )

private val FOOTBALL_GOAL =
    YearReviewLocalLandmark(
        heightCm = 244L,
        name = Res.string.insights_year_review_landmark_football_goal,
    )
private val EIFFEL_TOWER =
    YearReviewLocalLandmark(
        heightCm = 33_000L,
        name = Res.string.insights_year_review_landmark_eiffel_tower,
        silhouette = YearReviewSilhouette.EIFFEL_TOWER,
    )
private val PONT_DU_GARD =
    YearReviewLocalLandmark(
        heightCm = 4_877L,
        name = Res.string.insights_year_review_landmark_pont_du_gard,
    )
private val GATEWAY_OF_INDIA =
    YearReviewLocalLandmark(
        heightCm = 2_600L,
        name = Res.string.insights_year_review_landmark_gateway_of_india,
    )
private val HOLLYWOOD_SIGN =
    YearReviewLocalLandmark(
        heightCm = 1_370L,
        name = Res.string.insights_year_review_landmark_hollywood_sign,
    )
private val EMPIRE_STATE =
    YearReviewLocalLandmark(
        heightCm = 44_300L,
        name = Res.string.insights_year_review_landmark_empire_state,
        silhouette = YearReviewSilhouette.EMPIRE_STATE,
    )
private val CN_TOWER =
    YearReviewLocalLandmark(
        heightCm = 55_330L,
        name = Res.string.insights_year_review_landmark_cn_tower,
        silhouette = YearReviewSilhouette.CN_TOWER,
    )
private val KELPIES =
    YearReviewLocalLandmark(
        heightCm = 3_000L,
        name = Res.string.insights_year_review_landmark_kelpies,
    )
private val BLACKPOOL_TOWER =
    YearReviewLocalLandmark(
        heightCm = 15_810L,
        name = Res.string.insights_year_review_landmark_blackpool_tower,
    )
private val BERLIN_TV_TOWER =
    YearReviewLocalLandmark(
        heightCm = 36_800L,
        name = Res.string.insights_year_review_landmark_berlin_tv_tower,
        silhouette = YearReviewSilhouette.BERLIN_TV_TOWER,
    )
private val MATSUMOTO_CASTLE =
    YearReviewLocalLandmark(
        heightCm = 2_940L,
        name = Res.string.insights_year_review_landmark_matsumoto_castle,
    )
private val TOKYO_SKYTREE =
    YearReviewLocalLandmark(
        heightCm = 63_400L,
        name = Res.string.insights_year_review_landmark_tokyo_skytree,
    )
private val BIG_MERINO =
    YearReviewLocalLandmark(
        heightCm = 1_520L,
        name = Res.string.insights_year_review_landmark_big_merino,
    )
private val SYDNEY_TOWER =
    YearReviewLocalLandmark(
        heightCm = 30_900L,
        name = Res.string.insights_year_review_landmark_sydney_tower,
    )
private val OHAKUNE_CARROT =
    YearReviewLocalLandmark(
        heightCm = 750L,
        name = Res.string.insights_year_review_landmark_ohakune_carrot,
    )
private val SKY_TOWER =
    YearReviewLocalLandmark(
        heightCm = 32_800L,
        name = Res.string.insights_year_review_landmark_sky_tower,
    )
private val HOOK_LIGHTHOUSE =
    YearReviewLocalLandmark(
        heightCm = 3_500L,
        name = Res.string.insights_year_review_landmark_hook_lighthouse,
    )
private val SPIRE_OF_DUBLIN =
    YearReviewLocalLandmark(
        heightCm = 12_000L,
        name = Res.string.insights_year_review_landmark_spire_of_dublin,
    )
private val TORRE_DEL_MANGIA =
    YearReviewLocalLandmark(
        heightCm = 8_700L,
        name = Res.string.insights_year_review_landmark_torre_del_mangia,
    )
private val SEGOVIA_AQUEDUCT =
    YearReviewLocalLandmark(
        heightCm = 2_810L,
        name = Res.string.insights_year_review_landmark_segovia_aqueduct,
    )
private val COLLSEROLA_TOWER =
    YearReviewLocalLandmark(
        heightCm = 28_800L,
        name = Res.string.insights_year_review_landmark_collserola_tower,
    )
private val DE_NOORD =
    YearReviewLocalLandmark(
        heightCm = 3_330L,
        name = Res.string.insights_year_review_landmark_de_noord,
    )
private val EUROMAST =
    YearReviewLocalLandmark(
        heightCm = 18_460L,
        name = Res.string.insights_year_review_landmark_euromast,
    )
private val TORRE_LATINOAMERICANA =
    YearReviewLocalLandmark(
        heightCm = 18_130L,
        name = Res.string.insights_year_review_landmark_torre_latinoamericana,
    )
private val MERLION =
    YearReviewLocalLandmark(
        heightCm = 860L,
        name = Res.string.insights_year_review_landmark_merlion,
    )
private val SINGAPORE_FLYER =
    YearReviewLocalLandmark(
        heightCm = 16_500L,
        name = Res.string.insights_year_review_landmark_singapore_flyer,
    )
private val DANUBE_TOWER =
    YearReviewLocalLandmark(
        heightCm = 25_200L,
        name = Res.string.insights_year_review_landmark_danube_tower,
    )
private val ATOMIUM =
    YearReviewLocalLandmark(
        heightCm = 10_200L,
        name = Res.string.insights_year_review_landmark_atomium,
    )
private val NASINNEULA =
    YearReviewLocalLandmark(
        heightCm = 16_800L,
        name = Res.string.insights_year_review_landmark_nasinneula,
    )
private val LUCERNE_WATER_TOWER =
    YearReviewLocalLandmark(
        heightCm = 3_450L,
        name = Res.string.insights_year_review_landmark_lucerne_water_tower,
    )
private val DALA_HORSE =
    YearReviewLocalLandmark(
        heightCm = 1_300L,
        name = Res.string.insights_year_review_landmark_dala_horse,
    )
private val TURNING_TORSO =
    YearReviewLocalLandmark(
        heightCm = 19_000L,
        name = Res.string.insights_year_review_landmark_turning_torso,
    )
private val GREAT_BELT_BRIDGE =
    YearReviewLocalLandmark(
        heightCm = 25_400L,
        name = Res.string.insights_year_review_landmark_great_belt_bridge,
    )
private val WAWEL_DRAGON =
    YearReviewLocalLandmark(
        heightCm = 600L,
        name = Res.string.insights_year_review_landmark_wawel_dragon,
    )
private val VARSO_TOWER =
    YearReviewLocalLandmark(
        heightCm = 31_000L,
        name = Res.string.insights_year_review_landmark_varso_tower,
    )
private val OLD_TOWN_BRIDGE_TOWER =
    YearReviewLocalLandmark(
        heightCm = 4_700L,
        name = Res.string.insights_year_review_landmark_old_town_bridge_tower,
    )
private val JESTED_TOWER =
    YearReviewLocalLandmark(
        heightCm = 9_400L,
        name = Res.string.insights_year_review_landmark_jested_tower,
    )

internal val yearReviewRegions =
    listOf(
        YearReviewRegion("IN", "INR", landmarks = listOf(GATEWAY_OF_INDIA)),
        YearReviewRegion(
            "US",
            "USD",
            costcoHotDog(Res.string.insights_year_review_price_united_states),
            landmarks = listOf(HOLLYWOOD_SIGN, EMPIRE_STATE),
        ),
        YearReviewRegion("CA", "CAD", costcoHotDog(Res.string.insights_year_review_price_canada), landmarks = listOf(CN_TOWER)),
        YearReviewRegion("GB", "GBP", landmarks = listOf(KELPIES, BLACKPOOL_TOWER)),
        YearReviewRegion("DE", EURO, landmarks = listOf(FOOTBALL_GOAL, BERLIN_TV_TOWER)),
        YearReviewRegion("JP", "JPY", landmarks = listOf(MATSUMOTO_CASTLE, TOKYO_SKYTREE)),
        YearReviewRegion("AU", "AUD", landmarks = listOf(BIG_MERINO, SYDNEY_TOWER)),
        YearReviewRegion("NZ", "NZD", landmarks = listOf(OHAKUNE_CARROT, SKY_TOWER)),
        YearReviewRegion("IE", EURO, landmarks = listOf(HOOK_LIGHTHOUSE, SPIRE_OF_DUBLIN)),
        YearReviewRegion("FR", EURO, landmarks = listOf(PONT_DU_GARD, EIFFEL_TOWER)),
        YearReviewRegion("IT", EURO, landmarks = listOf(FOOTBALL_GOAL, TORRE_DEL_MANGIA)),
        YearReviewRegion("ES", EURO, landmarks = listOf(SEGOVIA_AQUEDUCT, COLLSEROLA_TOWER)),
        YearReviewRegion("NL", EURO, landmarks = listOf(DE_NOORD, EUROMAST)),
        YearReviewRegion("MX", "MXN", landmarks = listOf(TORRE_LATINOAMERICANA)),
        YearReviewRegion("SG", "SGD", landmarks = listOf(MERLION, SINGAPORE_FLYER)),
        YearReviewRegion("AT", EURO, landmarks = listOf(FOOTBALL_GOAL, DANUBE_TOWER)),
        YearReviewRegion("BE", EURO, landmarks = listOf(FOOTBALL_GOAL, ATOMIUM)),
        YearReviewRegion("FI", EURO, landmarks = listOf(FOOTBALL_GOAL, NASINNEULA)),
        YearReviewRegion("CH", "CHF", landmarks = listOf(LUCERNE_WATER_TOWER)),
        YearReviewRegion("SE", "SEK", landmarks = listOf(DALA_HORSE, TURNING_TORSO)),
        YearReviewRegion("DK", "DKK", landmarks = listOf(GREAT_BELT_BRIDGE)),
        YearReviewRegion("PL", "PLN", landmarks = listOf(WAWEL_DRAGON, VARSO_TOWER)),
        YearReviewRegion("CZ", "CZK", landmarks = listOf(OLD_TOWN_BRIDGE_TOWER, JESTED_TOWER)),
        // Fills in for a eurozone country without a part of its own.
        YearReviewRegion(YEAR_REVIEW_EUROZONE, EURO, landmarks = listOf(FOOTBALL_GOAL, EIFFEL_TOWER)),
    )

/**
 * The treat needs the phone's country and the budget's currency to agree; landmarks follow the country alone. A
 * eurozone country takes from the eurozone entry each part it lacks, the treat only for a euro budget.
 */
internal fun yearReviewLocals(
    regionCode: String,
    currencyCode: String,
    regions: List<YearReviewRegion> = yearReviewRegions,
): YearReviewLocals {
    val code = regionCode.uppercase()
    val own = regions.firstOrNull { it.code == code }
    val shared = regions.firstOrNull { it.code == YEAR_REVIEW_EUROZONE }?.takeIf { code in yearReviewEurozoneCountries }
    val treat = own?.takeIf { it.currencyCode == currencyCode }?.treat ?: shared?.takeIf { currencyCode == EURO }?.treat
    val landmarks = own?.landmarks.orEmpty().ifEmpty { shared?.landmarks.orEmpty() }
    return YearReviewLocals(treat, landmarks)
}
