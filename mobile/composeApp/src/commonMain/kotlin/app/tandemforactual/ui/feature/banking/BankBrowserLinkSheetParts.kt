@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.banking

import app.tandemforactual.ui.core.GB_COUNTRY_CODE
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.bank_country_at
import app.tandemforactual.ui.generated.resources.bank_country_be
import app.tandemforactual.ui.generated.resources.bank_country_bg
import app.tandemforactual.ui.generated.resources.bank_country_cy
import app.tandemforactual.ui.generated.resources.bank_country_cz
import app.tandemforactual.ui.generated.resources.bank_country_de
import app.tandemforactual.ui.generated.resources.bank_country_dk
import app.tandemforactual.ui.generated.resources.bank_country_ee
import app.tandemforactual.ui.generated.resources.bank_country_es
import app.tandemforactual.ui.generated.resources.bank_country_fi
import app.tandemforactual.ui.generated.resources.bank_country_fr
import app.tandemforactual.ui.generated.resources.bank_country_gb
import app.tandemforactual.ui.generated.resources.bank_country_gr
import app.tandemforactual.ui.generated.resources.bank_country_hr
import app.tandemforactual.ui.generated.resources.bank_country_hu
import app.tandemforactual.ui.generated.resources.bank_country_ie
import app.tandemforactual.ui.generated.resources.bank_country_is
import app.tandemforactual.ui.generated.resources.bank_country_it
import app.tandemforactual.ui.generated.resources.bank_country_li
import app.tandemforactual.ui.generated.resources.bank_country_lt
import app.tandemforactual.ui.generated.resources.bank_country_lu
import app.tandemforactual.ui.generated.resources.bank_country_lv
import app.tandemforactual.ui.generated.resources.bank_country_mt
import app.tandemforactual.ui.generated.resources.bank_country_nl
import app.tandemforactual.ui.generated.resources.bank_country_no
import app.tandemforactual.ui.generated.resources.bank_country_pl
import app.tandemforactual.ui.generated.resources.bank_country_pt
import app.tandemforactual.ui.generated.resources.bank_country_ro
import app.tandemforactual.ui.generated.resources.bank_country_se
import app.tandemforactual.ui.generated.resources.bank_country_si
import app.tandemforactual.ui.generated.resources.bank_country_sk

/** Names for the countries European bank providers serve. */
internal fun countryName(code: String): UiText =
    mapOf(
        GB_COUNTRY_CODE to Res.string.bank_country_gb,
        "DE" to Res.string.bank_country_de,
        "FR" to Res.string.bank_country_fr,
        "ES" to Res.string.bank_country_es,
        "IT" to Res.string.bank_country_it,
        "NL" to Res.string.bank_country_nl,
        "BE" to Res.string.bank_country_be,
        "IE" to Res.string.bank_country_ie,
        "AT" to Res.string.bank_country_at,
        "PT" to Res.string.bank_country_pt,
        "FI" to Res.string.bank_country_fi,
        "SE" to Res.string.bank_country_se,
        "DK" to Res.string.bank_country_dk,
        "NO" to Res.string.bank_country_no,
        "PL" to Res.string.bank_country_pl,
        "CZ" to Res.string.bank_country_cz,
        "SK" to Res.string.bank_country_sk,
        "SI" to Res.string.bank_country_si,
        "HR" to Res.string.bank_country_hr,
        "HU" to Res.string.bank_country_hu,
        "RO" to Res.string.bank_country_ro,
        "BG" to Res.string.bank_country_bg,
        "GR" to Res.string.bank_country_gr,
        "CY" to Res.string.bank_country_cy,
        "MT" to Res.string.bank_country_mt,
        "LU" to Res.string.bank_country_lu,
        "EE" to Res.string.bank_country_ee,
        "LV" to Res.string.bank_country_lv,
        "LT" to Res.string.bank_country_lt,
        "IS" to Res.string.bank_country_is,
        "LI" to Res.string.bank_country_li,
    )[code]?.let { uiText(it) } ?: code.asUiText()
