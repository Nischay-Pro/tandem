package app.tandemforactual.ui.feature.retirement

import app.tandemforactual.data.regions.global.pension.PublicPension
import app.tandemforactual.data.regions.global.retirement.RetirementPlan
import app.tandemforactual.data.regions.us.retirement.k401.EmployerMatch
import app.tandemforactual.data.regions.us.retirement.k401.Vesting
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.retirement_457b_final_years
import app.tandemforactual.ui.generated.resources.retirement_dpsp_pay_cap
import app.tandemforactual.ui.generated.resources.retirement_match_preset_full_four
import app.tandemforactual.ui.generated.resources.retirement_match_preset_full_three_half_two
import app.tandemforactual.ui.generated.resources.retirement_match_preset_half_six
import app.tandemforactual.ui.generated.resources.retirement_match_preset_thousand_tiers
import app.tandemforactual.ui.generated.resources.retirement_pension_au_age_description
import app.tandemforactual.ui.generated.resources.retirement_pension_au_age_source
import app.tandemforactual.ui.generated.resources.retirement_pension_ca_cpp_description
import app.tandemforactual.ui.generated.resources.retirement_pension_ca_cpp_source
import app.tandemforactual.ui.generated.resources.retirement_pension_ca_oas_description
import app.tandemforactual.ui.generated.resources.retirement_pension_ca_oas_source
import app.tandemforactual.ui.generated.resources.retirement_pension_ca_qpp_description
import app.tandemforactual.ui.generated.resources.retirement_pension_ca_qpp_source
import app.tandemforactual.ui.generated.resources.retirement_pension_de_statutory_description
import app.tandemforactual.ui.generated.resources.retirement_pension_de_statutory_source
import app.tandemforactual.ui.generated.resources.retirement_pension_eu_state_description
import app.tandemforactual.ui.generated.resources.retirement_pension_eu_state_source
import app.tandemforactual.ui.generated.resources.retirement_pension_in_eps_description
import app.tandemforactual.ui.generated.resources.retirement_pension_in_eps_source
import app.tandemforactual.ui.generated.resources.retirement_pension_nl_aow_description
import app.tandemforactual.ui.generated.resources.retirement_pension_nl_aow_source
import app.tandemforactual.ui.generated.resources.retirement_pension_uk_state_description
import app.tandemforactual.ui.generated.resources.retirement_pension_uk_state_source
import app.tandemforactual.ui.generated.resources.retirement_pension_us_social_security_description
import app.tandemforactual.ui.generated.resources.retirement_pension_us_social_security_source
import app.tandemforactual.ui.generated.resources.retirement_plan_au_super_concessional_description
import app.tandemforactual.ui.generated.resources.retirement_plan_au_super_non_concessional_description
import app.tandemforactual.ui.generated.resources.retirement_plan_ca_dpsp_description
import app.tandemforactual.ui.generated.resources.retirement_plan_ca_fhsa_description
import app.tandemforactual.ui.generated.resources.retirement_plan_ca_group_rrsp_description
import app.tandemforactual.ui.generated.resources.retirement_plan_ca_rpp_description
import app.tandemforactual.ui.generated.resources.retirement_plan_ca_rrsp_description
import app.tandemforactual.ui.generated.resources.retirement_plan_ca_tfsa_description
import app.tandemforactual.ui.generated.resources.retirement_plan_de_riester_description
import app.tandemforactual.ui.generated.resources.retirement_plan_de_ruerup_description
import app.tandemforactual.ui.generated.resources.retirement_plan_eu_occupational_pension_description
import app.tandemforactual.ui.generated.resources.retirement_plan_eu_private_pension_description
import app.tandemforactual.ui.generated.resources.retirement_plan_in_epf_description
import app.tandemforactual.ui.generated.resources.retirement_plan_in_eps_description
import app.tandemforactual.ui.generated.resources.retirement_plan_in_nps_description
import app.tandemforactual.ui.generated.resources.retirement_plan_in_ppf_description
import app.tandemforactual.ui.generated.resources.retirement_plan_in_vpf_description
import app.tandemforactual.ui.generated.resources.retirement_plan_nl_lijfrente_description
import app.tandemforactual.ui.generated.resources.retirement_plan_uk_isa_description
import app.tandemforactual.ui.generated.resources.retirement_plan_uk_lisa_description
import app.tandemforactual.ui.generated.resources.retirement_plan_uk_sipp_description
import app.tandemforactual.ui.generated.resources.retirement_plan_uk_workplace_pension_description
import app.tandemforactual.ui.generated.resources.retirement_plan_us_401k_description
import app.tandemforactual.ui.generated.resources.retirement_plan_us_457b_description
import app.tandemforactual.ui.generated.resources.retirement_plan_us_dependent_care_fsa_description
import app.tandemforactual.ui.generated.resources.retirement_plan_us_health_fsa_description
import app.tandemforactual.ui.generated.resources.retirement_plan_us_hsa_description
import app.tandemforactual.ui.generated.resources.retirement_plan_us_ira_description
import app.tandemforactual.ui.generated.resources.retirement_rpp_pay_cap
import app.tandemforactual.ui.generated.resources.retirement_vesting_preset_cliff
import app.tandemforactual.ui.generated.resources.retirement_vesting_preset_graded
import app.tandemforactual.ui.generated.resources.retirement_vesting_preset_right_away
import org.jetbrains.compose.resources.StringResource

private val planDescriptions =
    mapOf(
        "us-401k" to Res.string.retirement_plan_us_401k_description,
        "us-457b" to Res.string.retirement_plan_us_457b_description,
        "us-ira" to Res.string.retirement_plan_us_ira_description,
        "us-hsa" to Res.string.retirement_plan_us_hsa_description,
        "us-health-fsa" to Res.string.retirement_plan_us_health_fsa_description,
        "us-dependent-care-fsa" to Res.string.retirement_plan_us_dependent_care_fsa_description,
        "ca-rrsp" to Res.string.retirement_plan_ca_rrsp_description,
        "ca-group-rrsp" to Res.string.retirement_plan_ca_group_rrsp_description,
        "ca-rpp" to Res.string.retirement_plan_ca_rpp_description,
        "ca-dpsp" to Res.string.retirement_plan_ca_dpsp_description,
        "ca-tfsa" to Res.string.retirement_plan_ca_tfsa_description,
        "ca-fhsa" to Res.string.retirement_plan_ca_fhsa_description,
        "in-epf" to Res.string.retirement_plan_in_epf_description,
        "in-eps" to Res.string.retirement_plan_in_eps_description,
        "in-vpf" to Res.string.retirement_plan_in_vpf_description,
        "in-ppf" to Res.string.retirement_plan_in_ppf_description,
        "in-nps" to Res.string.retirement_plan_in_nps_description,
        "uk-workplace-pension" to Res.string.retirement_plan_uk_workplace_pension_description,
        "uk-sipp" to Res.string.retirement_plan_uk_sipp_description,
        "uk-isa" to Res.string.retirement_plan_uk_isa_description,
        "uk-lisa" to Res.string.retirement_plan_uk_lisa_description,
        "au-super-concessional" to Res.string.retirement_plan_au_super_concessional_description,
        "au-super-non-concessional" to Res.string.retirement_plan_au_super_non_concessional_description,
        "de-riester" to Res.string.retirement_plan_de_riester_description,
        "de-ruerup" to Res.string.retirement_plan_de_ruerup_description,
        "nl-lijfrente" to Res.string.retirement_plan_nl_lijfrente_description,
        "eu-occupational-pension" to Res.string.retirement_plan_eu_occupational_pension_description,
        "eu-private-pension" to Res.string.retirement_plan_eu_private_pension_description,
    )

private val pensionText =
    mapOf(
        "us-social-security" to
            (Res.string.retirement_pension_us_social_security_description to Res.string.retirement_pension_us_social_security_source),
        "ca-cpp" to (Res.string.retirement_pension_ca_cpp_description to Res.string.retirement_pension_ca_cpp_source),
        "ca-qpp" to (Res.string.retirement_pension_ca_qpp_description to Res.string.retirement_pension_ca_qpp_source),
        "ca-oas" to (Res.string.retirement_pension_ca_oas_description to Res.string.retirement_pension_ca_oas_source),
        "in-eps-pension" to (Res.string.retirement_pension_in_eps_description to Res.string.retirement_pension_in_eps_source),
        "uk-state-pension" to (Res.string.retirement_pension_uk_state_description to Res.string.retirement_pension_uk_state_source),
        "au-age-pension" to (Res.string.retirement_pension_au_age_description to Res.string.retirement_pension_au_age_source),
        "de-statutory-pension" to
            (Res.string.retirement_pension_de_statutory_description to Res.string.retirement_pension_de_statutory_source),
        "nl-aow" to (Res.string.retirement_pension_nl_aow_description to Res.string.retirement_pension_nl_aow_source),
        "eu-state-pension" to (Res.string.retirement_pension_eu_state_description to Res.string.retirement_pension_eu_state_source),
    )

internal val RetirementPlan.descriptionResource: StringResource get() = planDescriptions.getValue(id)

private val planLimitNotes =
    mapOf(
        "us-457b" to Res.string.retirement_457b_final_years,
        "ca-dpsp" to Res.string.retirement_dpsp_pay_cap,
        "ca-rpp" to Res.string.retirement_rpp_pay_cap,
    )

/** A limit the plan card can't work out on its own, to enter under Advanced. */
internal val RetirementPlan.limitNoteResource: StringResource? get() = planLimitNotes[id]

internal val PublicPension.descriptionResource: StringResource get() = pensionText.getValue(id).first

/** Where to find your own estimate. */
internal val PublicPension.sourceResource: StringResource get() = pensionText.getValue(id).second

/** [EmployerMatch.presets] with their names, in the same order. */
internal val matchPresets: List<Pair<StringResource, EmployerMatch>> =
    listOf(
        Res.string.retirement_match_preset_half_six,
        Res.string.retirement_match_preset_full_three_half_two,
        Res.string.retirement_match_preset_full_four,
        Res.string.retirement_match_preset_thousand_tiers,
    ).zip(EmployerMatch.presets)

/** [Vesting.presets] with their names, in the same order. */
internal val vestingPresets: List<Pair<StringResource, Vesting>> =
    listOf(
        Res.string.retirement_vesting_preset_right_away,
        Res.string.retirement_vesting_preset_cliff,
        Res.string.retirement_vesting_preset_graded,
    ).zip(Vesting.presets)
