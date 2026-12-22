package app.tandemforactual.data.store

import app.tandemforactual.data.counting.AccountClass
import app.tandemforactual.data.counting.CountingOptions
import app.tandemforactual.data.database.BudgetRecordEntity
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.ExchangeRate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class StoredCountingTest {
    private val records =
        listOf(
            storedRecord("budget-settings", "display", """{"currencyCode":"EUR","currencySymbol":"E","currencyFractionDigits":2}"""),
            storedRecord("account", "checking", """{"id":"checking","name":"Checking"}""", "Checking"),
            storedRecord("account", "shares", """{"id":"shares","name":"Shares","offbudget":true}""", "Shares"),
            storedRecord("account", "travel", """{"id":"travel","name":"Travel"}""", "Travel"),
            storedRecord("category", "food", """{"id":"food","name":"Food"}""", "Food"),
            storedRecord("category", "gifts", """{"id":"gifts","name":"Gifts","hidden":true}""", "Gifts"),
            storedRecord("category", "blank", """{"id":"blank"}""", " "),
            storedRecord("transaction", "pay", """{"date":"2026-11-01","account":"checking","amount":50000}"""),
            storedRecord("transaction", "shop", """{"date":"2026-11-03","account":"checking","category":"food","amount":-5000}"""),
            storedRecord("transaction", "gift", """{"date":"2026-11-04","account":"checking","category":"gifts","amount":-2000}"""),
            storedRecord("transaction", "stock", """{"date":"2026-11-05","account":"shares","amount":100000}"""),
            storedRecord("transaction", "abroad", """{"date":"2026-11-06","account":"travel","category":"food","amount":-1000}"""),
            storedRecord("transaction", "october", """{"date":"2026-10-10","account":"checking","category":"food","amount":-3000}"""),
        )

    private val chosen =
        ACTUAL_PLAN.copy(
            options = CountingOptions(investmentsInNetWorth = false, hiddenCategoriesInSpending = false),
            chosenKinds = mapOf("shares" to AccountKind.INVESTMENT),
            accountCurrencies = mapOf("travel" to "USD", "checking" to "EUR"),
            rates = listOf(ExchangeRate("USD", "EUR", "0.5", "2026-11-01")),
        )

    @Test
    fun actualsOwnCountingAddsUpEveryCategoryAndAccount() =
        withStoredBudget(records) { repository ->
            val counting = storedCounting(repository, "budget", ACTUAL_PLAN)
            val november = counting.flows("2026-11", "2026-11-30")
            assertEquals(8_000L, november.spendingMinor)
            assertEquals(50_000L, november.incomeMinor)
            assertEquals(3_000L, counting.flows("2026-10", "2026-11-30").spendingMinor)
            val worth = counting.netWorth("2026-11-30")
            assertEquals(140_000L, worth.assets.totalMinor)
            assertEquals(1_000L, worth.debts.totalMinor)
            assertEquals(mapOf("food" to "Food", "gifts" to "Gifts"), counting.categoryNames)
        }

    @Test
    fun theChoicesKindsAndCurrenciesInThePlanApply() =
        withStoredBudget(records) { repository ->
            val counting = storedCounting(repository, "budget", chosen)
            val november = counting.flows("2026-11", "2026-11-15")
            assertEquals(mapOf("food" to 5_500L), november.spendingByCategory)
            assertEquals("2026-11-15", november.window.through)
            val worth = counting.netWorth("2026-11-30")
            assertEquals(40_000L, worth.assets.totalMinor)
            assertEquals(500L, worth.debts.totalMinor)
        }

    @Test
    fun beforeTheFirstSyncItCountsInThePhonesCurrencyAsTheAppDoes() =
        withStoredBudget(records.drop(1)) { repository ->
            val counting = storedCounting(repository, "budget", chosen.copy(deviceCurrency = "EUR"))
            assertEquals(5_500L, counting.flows("2026-11", "2026-11-30").spendingMinor)
        }

    @Test
    fun aBudgetWithNoCurrencyCountsInThePhonesCurrency() =
        withStoredBudget(
            listOf(storedRecord("budget-settings", "display", """{"currencyCode":"","currencySymbol":"","currencyFractionDigits":2}""")) +
                records.drop(1),
        ) { repository ->
            val counting = storedCounting(repository, "budget", chosen.copy(deviceCurrency = "EUR"))
            assertEquals(5_500L, counting.flows("2026-11", "2026-11-30").spendingMinor)
        }

    @Test
    fun anAccountsClassComesFromItsChosenLinkedOrGuessedKind() {
        val accounts =
            listOf(
                account("picked", """{"name":"Everyday"}""", "Everyday"),
                account("pension", """{}""", "Work"),
                account("typed", """{"type":"mortgage"}""", "Home"),
                account("official", """{"official_name":"Roth IRA","type":" "}""", "Mine"),
                account("named", """{}""", "Bitcoin wallet"),
                account("plain", null, null),
            )
        assertEquals(
            mapOf(
                "picked" to AccountClass.DEBT,
                "pension" to AccountClass.RETIREMENT,
                "typed" to AccountClass.DEBT,
                "official" to AccountClass.RETIREMENT,
                "named" to AccountClass.CRYPTO,
                "plain" to AccountClass.EVERYDAY,
            ),
            accountClassesOf(accounts, mapOf("picked" to AccountKind.LOAN), mapOf("pension" to AccountKind.RETIREMENT)),
        )
    }

    @Test
    fun countingReadsEachRecordWithItsId() {
        val sources =
            countingSources(
                listOf(account("food", """{"name":"Food"}""", "Food")),
                emptyList(),
                emptyList(),
                listOf(account("bad", "nope", null)),
            )
        assertEquals(
            JsonObject(mapOf("name" to JsonPrimitive("Food"), "id" to JsonPrimitive("food"))),
            sources.categories.single(),
        )
        assertEquals(JsonObject(mapOf("id" to JsonPrimitive("bad"))), sources.accounts.single())
        assertNull(sources.transactions.firstOrNull())
    }

    private fun account(
        id: String,
        json: String?,
        name: String?,
    ) = BudgetRecordEntity(
        budgetId = "budget",
        recordType = "account",
        recordId = id,
        remoteJson = json,
        remoteRevision = null,
        localJson = null,
        localDeleted = false,
        remoteDeleted = false,
        syncGeneration = "g",
        recordDate = null,
        accountId = null,
        categoryId = null,
        payeeId = null,
        amountMinor = null,
        budgetMonth = null,
        displayName = name,
    )
}
