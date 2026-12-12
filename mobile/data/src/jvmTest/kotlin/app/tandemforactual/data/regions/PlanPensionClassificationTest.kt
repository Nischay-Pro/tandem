package app.tandemforactual.data.regions

import app.tandemforactual.data.planning.RetirementContributions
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
import app.tandemforactual.data.regions.global.retirement.RetirementPlans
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
import kotlin.test.Test
import kotlin.test.assertEquals

class PlanPensionClassificationTest {
    private val americas = setOf(K401, Ira, Governmental457b, Rrsp, GroupRrsp, Rpp, Dpsp)
    private val europe = setOf(Sipp, UkPension, OccupationalPension, PrivatePension, Riester, Ruerup, Lijfrente)
    private val asiaPacific = setOf(AuSuper, AuSuperNonConcessional, Epf, Vpf, Nps, Eps)
    private val pensions = americas + europe + asiaPacific
    private val savings = setOf(Isa, Lisa, Tfsa, Fhsa, Ppf, Hsa, HealthFsa, DependentCareFsa)

    @Test
    fun everyPlanIsClassifiedAsAPensionOrNot() {
        assertEquals(20, pensions.size)
        assertEquals(8, savings.size)
        assertEquals(pensions + savings, RetirementPlans.all.toSet())
        assertEquals(pensions, RetirementPlans.all.filter { it.isPension }.toSet())
        assertEquals(savings, RetirementPlans.all.filterNot { it.isPension }.toSet())
    }

    @Test
    fun onlyPensionsMoveIntoAUkPensionAsTransfers() {
        RetirementPlans.all.forEach { plan ->
            assertEquals(plan.isPension, RetirementContributions.isRollover(plan.id, Sipp.id), plan.id)
            assertEquals(plan.isPension, RetirementContributions.isRollover(plan.id, UkPension.id), plan.id)
        }
    }
}
