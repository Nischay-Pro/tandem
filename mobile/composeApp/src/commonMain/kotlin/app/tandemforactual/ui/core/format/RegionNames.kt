package app.tandemforactual.ui.core.format

import androidx.compose.runtime.Composable
import app.tandemforactual.data.regions.Region
import app.tandemforactual.ui.core.GB_COUNTRY_CODE
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bank_country_cz
import app.tandemforactual.ui.generated.resources.bank_country_de
import app.tandemforactual.ui.generated.resources.bank_country_dk
import app.tandemforactual.ui.generated.resources.bank_country_gb
import app.tandemforactual.ui.generated.resources.bank_country_hu
import app.tandemforactual.ui.generated.resources.bank_country_nl
import app.tandemforactual.ui.generated.resources.bank_country_pl
import app.tandemforactual.ui.generated.resources.bank_country_ro
import app.tandemforactual.ui.generated.resources.bank_country_se
import app.tandemforactual.ui.generated.resources.region_au
import app.tandemforactual.ui.generated.resources.region_br
import app.tandemforactual.ui.generated.resources.region_ca
import app.tandemforactual.ui.generated.resources.region_eu
import app.tandemforactual.ui.generated.resources.region_everywhere
import app.tandemforactual.ui.generated.resources.region_in
import app.tandemforactual.ui.generated.resources.region_nz
import app.tandemforactual.ui.generated.resources.region_us
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal val Region.nameResource: StringResource
    get() =
        when (this) {
            Region.GLOBAL -> Res.string.region_everywhere
            Region.US -> Res.string.region_us
            Region.CA -> Res.string.region_ca
            Region.EU -> Res.string.region_eu
            Region.UK -> Res.string.bank_country_gb
            Region.BR -> Res.string.region_br
            Region.NZ -> Res.string.region_nz
            Region.IN -> Res.string.region_in
            Region.AU -> Res.string.region_au
            Region.DE -> Res.string.bank_country_de
            Region.NL -> Res.string.bank_country_nl
            Region.CZ -> Res.string.bank_country_cz
            Region.DK -> Res.string.bank_country_dk
            Region.HU -> Res.string.bank_country_hu
            Region.PL -> Res.string.bank_country_pl
            Region.RO -> Res.string.bank_country_ro
            Region.SE -> Res.string.bank_country_se
        }

/** The code of the region's flag: GB for the United Kingdom, EU for the European Union, or null for [Region.GLOBAL]. */
internal val Region.flagCode: String?
    get() =
        when (this) {
            Region.GLOBAL -> null
            Region.UK -> GB_COUNTRY_CODE
            else -> name
        }

@Composable
internal fun Region.displayName(): String = stringResource(nameResource)

/** Every region's name in the device language, for joining or searching outside composable lambdas. */
@Composable
internal fun regionNames(): Map<Region, String> = Region.entries.associateWith { it.displayName() }
