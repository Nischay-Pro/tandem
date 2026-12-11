package app.tandemforactual.data.planning

import app.tandemforactual.data.regions.ca.retirement.tfsa.Tfsa
import app.tandemforactual.data.regions.us.retirement.ira.Ira
import app.tandemforactual.data.regions.us.retirement.k401.K401
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class RetirementLinkedAccountsTest {
    private val twoTfsas = RetirementProfile(Tfsa.id, accountIds = listOf("td", "ws"), roomStart = RoomStart(2026, 700_000))
    private val movements =
        mapOf(
            "td" to
                listOf(
                    AccountMovement("2026-02-01", 300_000, "Deposit"),
                    AccountMovement("2026-03-01", -100_000, otherAccountId = "ws"),
                ),
            "ws" to
                listOf(
                    AccountMovement("2026-03-01", 100_000, otherAccountId = "td"),
                    AccountMovement("2026-04-01", 200_000, "Deposit"),
                ),
        )

    @Test
    fun aPlanKeepsEveryLinkedAccount() {
        assertEquals(JsonArray(listOf(JsonPrimitive("td"), JsonPrimitive("ws"))), twoTfsas.toJson()["accountIds"])
        assertEquals(twoTfsas, RetirementProfile.fromJson(Tfsa.id, twoTfsas.toJson()))
        val ids = listOf(JsonPrimitive("a"), JsonPrimitive(" "), JsonPrimitive("a"), JsonObject(emptyMap()))
        val odd = JsonObject(mapOf("accountIds" to JsonArray(ids)))
        assertEquals(listOf("a"), RetirementProfile.fromJson(Tfsa.id, odd).accountIds)
        assertEquals(emptyList<String>(), RetirementProfile.fromJson(Tfsa.id, JsonObject(emptyMap())).accountIds)
    }

    @Test
    fun everyLinkedAccountMapsToItsPlans() {
        val profiles = listOf(twoTfsas, RetirementProfile(K401.id, accountIds = listOf("ws", "old")))
        assertEquals(
            mapOf("td" to setOf(Tfsa.id), "ws" to setOf(Tfsa.id, K401.id), "old" to setOf(K401.id)),
            RetirementContributions.linkedPlans(profiles),
        )
    }

    @Test
    fun depositsAddUpAcrossAccountsAndMovesBetweenThemDoNotCount() {
        val planAccounts = RetirementContributions.linkedPlans(listOf(twoTfsas))
        val years = RetirementContributions.acrossAccounts(Tfsa, twoTfsas.accountIds, movements, planAccounts, UkPensionPayees())
        val year = years.getValue(2026)
        assertEquals(listOf(500_000L, 0L, 0L), listOf(year.ownMinor, year.rolloverMinor, year.withdrawnMinor))
        val room = RetirementRoom.forYear(Tfsa, twoTfsas, 2026, years, 2026)
        assertEquals(500_000, room.yoursMinor)
        assertEquals(200_000, room.roomMinor)
        val once = RetirementContributions.acrossAccounts(Tfsa, listOf("td", "td"), movements, planAccounts, UkPensionPayees())
        assertEquals(listOf(300_000L, -100_000L), once.getValue(2026).let { listOf(it.ownMinor, it.rolloverMinor) })
    }

    @Test
    fun theSavingsRateAddsEveryLinkedAccountOnce() {
        val oldPlan = RetirementProfile(K401.id, accountIds = listOf("work", "old"), salaryMinor = 10_000_000)
        val sharing = RetirementProfile(Ira.id, accountIds = listOf("old"))
        val deposits =
            mapOf(
                "work" to listOf(AccountMovement("2026-03-01", 400_000, "Payroll")),
                "old" to listOf(AccountMovement("2026-03-01", 100_000, "Payroll")),
            )
        val rate = RetirementProgress.savingsRate(listOf(oldPlan, sharing), deposits, "2026-06-15", Salary(10_000_000, "USD"))
        assertEquals(SavingsRate(500_000, 0, 10_000_000, "USD"), rate)
    }
}
