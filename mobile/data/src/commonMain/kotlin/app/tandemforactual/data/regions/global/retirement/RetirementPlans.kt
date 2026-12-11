package app.tandemforactual.data.regions.global.retirement

import app.tandemforactual.data.regions.Region
import app.tandemforactual.data.regions.au.retirement.nonconcessional.AuSuperNonConcessional
import app.tandemforactual.data.regions.au.retirement.superannuation.AuSuper
import app.tandemforactual.data.regions.ca.retirement.dpsp.Dpsp
import app.tandemforactual.data.regions.ca.retirement.fhsa.Fhsa
import app.tandemforactual.data.regions.ca.retirement.grouprrsp.GroupRrsp
import app.tandemforactual.data.regions.ca.retirement.rpp.Rpp
import app.tandemforactual.data.regions.ca.retirement.rrsp.Rrsp
import app.tandemforactual.data.regions.ca.retirement.tfsa.Tfsa
import app.tandemforactual.data.regions.de.retirement.riester.Riester
import app.tandemforactual.data.regions.de.retirement.ruerup.Ruerup
import app.tandemforactual.data.regions.eu.retirement.occupational.OccupationalPension
import app.tandemforactual.data.regions.eu.retirement.personal.PrivatePension
import app.tandemforactual.data.regions.india.retirement.epf.Epf
import app.tandemforactual.data.regions.india.retirement.eps.Eps
import app.tandemforactual.data.regions.india.retirement.nps.Nps
import app.tandemforactual.data.regions.india.retirement.ppf.Ppf
import app.tandemforactual.data.regions.india.retirement.vpf.Vpf
import app.tandemforactual.data.regions.nl.retirement.lijfrente.Lijfrente
import app.tandemforactual.data.regions.uk.retirement.isa.Isa
import app.tandemforactual.data.regions.uk.retirement.lisa.Lisa
import app.tandemforactual.data.regions.uk.retirement.pension.UkPension
import app.tandemforactual.data.regions.uk.retirement.sipp.Sipp
import app.tandemforactual.data.regions.us.retirement.dcfsa.DependentCareFsa
import app.tandemforactual.data.regions.us.retirement.fsa.HealthFsa
import app.tandemforactual.data.regions.us.retirement.gov457b.Governmental457b
import app.tandemforactual.data.regions.us.retirement.hsa.Hsa
import app.tandemforactual.data.regions.us.retirement.ira.Ira
import app.tandemforactual.data.regions.us.retirement.k401.K401

/** Every retirement and tax-advantaged account type Tandem knows. Register new plans here. */
object RetirementPlans {
    val all: List<RetirementPlan> =
        listOf(
            K401,
            Governmental457b,
            Ira,
            Hsa,
            HealthFsa,
            DependentCareFsa,
            Rrsp,
            GroupRrsp,
            Rpp,
            Dpsp,
            Tfsa,
            Fhsa,
            Epf,
            Eps,
            Vpf,
            Ppf,
            Nps,
            UkPension,
            Sipp,
            Isa,
            Lisa,
            AuSuper,
            AuSuperNonConcessional,
            Riester,
            Ruerup,
            Lijfrente,
            OccupationalPension,
            PrivatePension,
        )

    fun forRegion(region: Region): List<RetirementPlan> = all.filter { it.region == region }

    fun byId(id: String): RetirementPlan? = all.firstOrNull { it.id == id }

    val regions: List<Region> get() = all.map { it.region }.distinct()
}
