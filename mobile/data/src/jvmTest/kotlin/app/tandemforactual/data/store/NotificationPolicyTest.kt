package app.tandemforactual.data.store

import androidx.room3.Room
import app.tandemforactual.data.database.TandemDatabase
import app.tandemforactual.data.database.openTandemDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class NotificationPolicyTest {
    @Test
    fun quietHoursWrapPastMidnight() {
        val night = QuietHours(22 * 60, 7 * 60)
        assertTrue(night.contains(23 * 60))
        assertTrue(night.contains(60))
        assertFalse(night.contains(12 * 60))
        val lunch = QuietHours(12 * 60, 13 * 60)
        assertTrue(lunch.contains(12 * 60 + 30))
        assertFalse(lunch.contains(13 * 60))
        assertEquals(night, QuietHours.parse(night.encode()))
        assertNull(QuietHours.parse(null))
        assertNull(QuietHours.parse("10"))
        assertNull(QuietHours.parse("10-10"))
        assertNull(QuietHours.parse("10-2000"))
        assertNull(QuietHours.parse("a-b"))
    }

    @Test
    fun readsPreferencesWithDefaults() {
        val defaults = NotificationPolicy.read(emptyMap())
        assertEquals(emptySet(), defaults.enabled)
        assertNull(defaults.quietHours)
        assertEquals(NotificationPolicy.DEFAULT_LARGE_TRANSACTION_MINOR, defaults.largeTransactionMinor)
        assertEquals(NotificationPolicy.DEFAULT_BILL_LEAD_DAYS, defaults.billLeadDays)
        assertFalse(defaults.hideAmounts)

        val custom =
            NotificationPolicy.read(
                mapOf(
                    "upcomingBillAlerts" to "true",
                    "syncReminders" to "false",
                    NotificationPolicy.QUIET_HOURS to "1320-420",
                    NotificationPolicy.LARGE_TRANSACTION_MINOR to "0",
                    NotificationPolicy.BILL_LEAD_DAYS to "40",
                    "privacyModeEnabled" to "true",
                ),
            )
        assertTrue(AlertKind.UPCOMING_BILLS in custom.enabled)
        assertFalse(AlertKind.SYNC_FAILURE in custom.enabled)
        assertEquals(NotificationPolicy.DEFAULT_LARGE_TRANSACTION_MINOR, custom.largeTransactionMinor)
        assertEquals(14, custom.billLeadDays)
        assertTrue(custom.hideAmounts)
        assertFalse(custom.hideNames)
        assertEquals("Rent", custom.shownName("Rent"))
        val namesHidden = NotificationPolicy.read(mapOf("privacyModeEnabled" to "true", "privacyMaskNames" to "true"))
        assertTrue(namesHidden.hideNames)
        assertEquals("•••••", namesHidden.shownName("Rent"))
        assertFalse(NotificationPolicy.read(mapOf("privacyMaskNames" to "true")).hideNames)
        assertFalse(custom.allows(AlertKind.UPCOMING_BILLS, 23 * 60))
        assertTrue(custom.allows(AlertKind.UPCOMING_BILLS, 12 * 60))
        assertFalse(custom.allows(AlertKind.SYNC_FAILURE, 12 * 60))
        assertEquals(2500L, NotificationPolicy.read(mapOf(NotificationPolicy.LARGE_TRANSACTION_MINOR to "2500")).largeTransactionMinor)
    }

    @Test
    fun encryptedBudgetsGetGenericTextUnlessDetailsAreAllowed() {
        val private = NotificationPolicy.read(emptyMap())
        val detailed = NotificationPolicy.read(mapOf(NotificationPolicy.ENCRYPTED_DETAILS to "true"))
        assertFalse(private.encryptedDetails)
        assertTrue(detailed.encryptedDetails)
        val expected =
            mapOf(
                AlertKind.OVERSPENDING to "A category is over budget this month.",
                AlertKind.UPCOMING_BILLS to "A bill is due soon.",
                AlertKind.CARD_DUE to "A card payment is due soon.",
                AlertKind.LARGE_TRANSACTION to "New transaction to review.",
                AlertKind.UNCATEGORIZED to "New transaction to review.",
                AlertKind.BANK_SYNC_FAILURE to "A bank connection needs attention.",
                AlertKind.YEAR_REVIEW to "Your annual money recap is ready to explore.",
                AlertKind.NEEDS_REVIEW to "Open Tandem to see what changed.",
            )
        expected.forEach { (kind, text) ->
            val alert = LocalAlert(kind, "Title", "€12.40 at Corner Café came in.")
            assertEquals(LocalAlert(kind, "Title", text), private.forBudget(alert, encrypted = true))
            assertEquals(alert, private.forBudget(alert, encrypted = false))
            assertEquals(alert, detailed.forBudget(alert, encrypted = true))
        }
        assertEquals("A category is over budget this month.", private.overspendingForBudget("Groceries is over budget.", encrypted = true))
        assertEquals("Groceries is over budget.", private.overspendingForBudget("Groceries is over budget.", encrypted = false))
        assertEquals("Groceries is over budget.", detailed.overspendingForBudget("Groceries is over budget.", encrypted = true))
        assertNull(private.overspendingForBudget(null, encrypted = true))
    }

    private val allAlertsOn = AlertKind.entries.associate { it.preference to "true" }

    private fun withRepository(block: suspend (LocalBudgetRepository, AppPreferencesStore) -> Unit) =
        runBlocking {
            val database =
                openTandemDatabase(Room.inMemoryDatabaseBuilder<TandemDatabase>().setQueryCoroutineContext(Dispatchers.IO))
            try {
                block(LocalBudgetRepository(database) { 1L }, AppPreferencesStore(database))
            } finally {
                database.close()
            }
        }

    private suspend fun LocalBudgetRepository.load(records: List<RemoteBudgetRecord>) =
        applyFullSnapshot(budgetId = "budget", generation = "g", cursor = "1", expectedCheckpoint = null, records = records)

    private fun record(
        type: String,
        id: String,
        json: String,
    ): RemoteBudgetRecord {
        val body =
            runCatching {
                kotlinx.serialization.json.Json.parseToJsonElement(
                    json,
                ) as kotlinx.serialization.json.JsonObject
            }.getOrNull()

        fun text(name: String) = (body?.get(name) as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content
        return RemoteBudgetRecord(
            "budget",
            type,
            id,
            "r-$id",
            json,
            "g",
            recordDate = text("date"),
            accountId = text("account"),
            categoryId = text("category"),
            payeeId = text("payee"),
            amountMinor = (body?.get("amount") as? kotlinx.serialization.json.JsonPrimitive)?.content?.toLongOrNull(),
            displayMetadata = text("name")?.let { BudgetRecordDisplayMetadata(it, null) },
        )
    }

    @Test
    fun linkedTransactionPaysTheBill() =
        withRepository { repository, _ ->
            val monthly = """{"frequency":"monthly","start":"2026-10-22","interval":1,"patterns":[],"endMode":"never"}"""
            repository.load(
                listOf(
                    record("schedule", "rent", """{"name":"Rent","next_date":"2026-11-22","amount":-1,"date":$monthly}"""),
                    record("schedule", "gym", """{"name":"Gym","next_date":"2026-11-22","amount":-1,"date":"2026-11-22"}"""),
                    record("schedule", "pay", """{"name":"Pay","next_date":"2026-11-23","amount":1}"""),
                    record("transaction", "t1", """{"date":"2026-11-22","schedule":"rent"}"""),
                    record("transaction", "t2", """{"date":"2026-11-21","schedule":"gym"}"""),
                    record("transaction", "t3", """{"date":"2026-11-22"}"""),
                    record(
                        "schedule",
                        "club",
                        """{"name":"Club","next_date":"2026-11-22","amount":-1,"date":"2026-11-22","rule":"exact"}""",
                    ),
                    record(
                        "rule",
                        "exact",
                        """{"conditions":[{"field":"payee","op":"is","value":"p"},{"field":"date","op":"is","value":"2026-11-22"}]}""",
                    ),
                    record("transaction", "t4", """{"date":"2026-11-21","schedule":"club"}"""),
                    record("schedule", "fee", """{"name":"Fee","next_date":"2026-12-01","amount":-1,"rule":"plain"}"""),
                    record("rule", "plain", """{"conditions":[{"field":"payee","op":"is","value":"p"}]}"""),
                ),
            )
            assertEquals(mapOf("exact" to "is"), repository.scheduleDateOps("budget", listOf("exact", "plain")))
            assertEquals(
                listOf("club@2026-11-22", "pay@2026-11-23"),
                dueSchedules(repository, "budget", "2026-11-22", "2026-11-30").map { it.key },
            )
            assertEquals(
                listOf("rent@2026-12-22", "pay@2026-11-23", "club@2026-11-22", "fee@2026-12-01").sorted(),
                dueSchedules(repository, "budget", "2026-11-22", "2026-12-31").map { it.key }.sorted(),
            )
        }

    @Test
    fun hidesBillNamesWhenNamesAreHidden() =
        withRepository { repository, preferences ->
            repository.load(
                listOf(
                    record("schedule", "rent", """{"name":"Rent","next_date":"2026-11-22","amount":-150000}"""),
                    record("schedule", "pay", """{"name":"Pay","next_date":"2026-11-22","amount":165000}"""),
                    record("schedule", "gym", """{"name":"","next_date":"2026-11-23","amount":{"num1":-1000,"num2":-2001}}"""),
                ),
            )
            val hidden = NotificationPolicy.read(allAlertsOn).copy(hideNames = true)
            assertEquals(
                "••••• and 1 more are due in the next 3 days.",
                upcomingBillsAlert(repository, preferences, "budget", "2026-11-21", hidden) { minor -> "$$minor" }?.message,
            )
        }

    @Test
    fun announcesEachUpcomingBillOnce() =
        withRepository { repository, preferences ->
            repository.load(
                listOf(
                    record("schedule", "rent", """{"name":"Rent","next_date":"2026-11-22","amount":-150000}"""),
                    record("schedule", "pay", """{"name":"Pay","next_date":"2026-11-22","amount":165000}"""),
                    record("schedule", "gym", """{"name":"","next_date":"2026-11-23","amount":{"num1":-1000,"num2":-2001}}"""),
                    record("schedule", "late", """{"name":"Later","next_date":"2026-12-30","amount":-1}"""),
                    record("schedule", "past", """{"name":"Past","next_date":"2026-11-01"}"""),
                    record("schedule", "done", """{"name":"Done","next_date":"2026-11-22","completed":true}"""),
                    record("schedule", "nodate", """{"name":"No date"}"""),
                ),
            )
            val due = dueSchedules(repository, "budget", "2026-11-21", "2026-11-24")
            assertEquals(setOf("rent", "pay", "gym"), due.map { it.scheduleId }.toSet())
            assertEquals(-1_500L, due.single { it.scheduleId == "gym" }.amountMinor)
            val policy = NotificationPolicy.read(allAlertsOn)
            val format = { minor: Long -> "$$minor" }
            val first = upcomingBillsAlert(repository, preferences, "budget", "2026-11-21", policy, format)
            assertEquals("Rent and 1 more are due in the next 3 days.", first?.message)
            assertEquals(AlertKind.UPCOMING_BILLS, first?.kind)
            assertFalse(first?.urgent ?: true)
            assertNull(upcomingBillsAlert(repository, preferences, "budget", "2026-11-21", policy, format))

            preferences.putValue("internal:announced-bills:budget", "gym@2026-11-23")
            assertEquals(
                "Rent is due soon for $150000.",
                upcomingBillsAlert(repository, preferences, "budget", "2026-11-21", policy, format)?.message,
            )
            preferences.putValue("internal:announced-bills:budget", "rent@2026-11-22")
            assertEquals(
                "A scheduled payment is due soon for $1500.",
                upcomingBillsAlert(repository, preferences, "budget", "2026-11-21", policy, format)?.message,
            )
            preferences.putValue("internal:announced-bills:budget", "gym@2026-11-23")
            assertEquals(
                "Rent is due soon.",
                upcomingBillsAlert(repository, preferences, "budget", "2026-11-21", policy.copy(hideAmounts = true), format)?.message,
            )
            preferences.putValue("internal:announced-bills:budget", "gym@2026-11-23")
            assertEquals(
                "••••• is due soon.",
                upcomingBillsAlert(
                    repository,
                    preferences,
                    "budget",
                    "2026-11-21",
                    policy.copy(hideAmounts = true, hideNames = true),
                    format,
                )?.message,
            )
            preferences.putValue("internal:announced-bills:budget", "gym@2026-11-23")
            assertFalse(upcomingBillsAlert(repository, preferences, "budget", "2026-11-22", policy, format)?.urgent ?: true)
            preferences.putValue("internal:announced-bills:budget", "gym@2026-11-23")
            val urgentPolicy = NotificationPolicy.read(allAlertsOn + (NotificationPolicy.TIME_SENSITIVE_BILLS to "true"))
            assertTrue(upcomingBillsAlert(repository, preferences, "budget", "2026-11-22", urgentPolicy, format)?.urgent ?: false)
        }

    @Test
    fun aCheckSavesNothingUntilItIsRecorded() =
        withRepository { repository, preferences ->
            repository.load(listOf(record("schedule", "rent", """{"name":"Rent","next_date":"2026-11-22","amount":-1}""")))
            val key = "internal:announced-bills:budget"
            val policy = NotificationPolicy.read(allAlertsOn)
            val checked = checkUpcomingBills(repository, preferences, "budget", "2026-11-22", policy) { "$$it" }
            assertEquals("Rent is due today for $1.", checked.alert?.message)
            assertNull(preferences.read()[key])
            assertEquals(checked.alert, checked.record(preferences))
            assertEquals("rent@2026-11-22", preferences.read()[key])

            val due = dueSchedules(repository, "budget", "2026-11-22", "2026-11-22")
            assertEquals(due, unannouncedSchedules(preferences, "other", due))
            assertEquals(emptyList(), unannouncedSchedules(preferences, "other", due))
        }

    @Test
    fun billsDueTodayOrTomorrowSaySo() =
        withRepository { repository, preferences ->
            repository.load(
                listOf(
                    record("schedule", "rent", """{"name":"Rent","next_date":"2026-11-22","amount":-150000}"""),
                    record("schedule", "gym", """{"name":"Gym","next_date":"2026-11-23","amount":-1500}"""),
                    record("schedule", "phone", """{"name":"Phone","next_date":"2026-11-23","amount":-2500}"""),
                ),
            )
            val policy = NotificationPolicy.read(allAlertsOn).copy(billLeadDays = 1)
            val alert: suspend (String) -> LocalAlert? = { today ->
                preferences.putValue("internal:announced-bills:budget", "")
                upcomingBillsAlert(repository, preferences, "budget", today, policy) { "$$it" }
            }
            val tomorrow = alert("2026-11-21")
            assertEquals("Rent is due soon for $150000.", tomorrow?.message)
            assertFalse(tomorrow?.dueToday ?: true)
            assertEquals("Rent and 2 more are due by tomorrow.", alert("2026-11-22")?.message)
            assertEquals("Gym and 1 more are due today.", alert("2026-11-23")?.message)
            preferences.putValue("internal:announced-bills:budget", "gym@2026-11-23")
            val today = upcomingBillsAlert(repository, preferences, "budget", "2026-11-23", policy) { "$$it" }!!
            assertEquals("Phone is due today for $2500.", today.message)
            assertEquals("A bill is due today.", policy.forBudget(today, encrypted = true).message)
        }

    @Test
    fun announcesSubscriptionPriceRisesOnce() =
        withRepository { repository, preferences ->
            fun charges(
                payee: String,
                vararg amounts: Long,
            ) = amounts.mapIndexed { index, amount ->
                record(
                    "transaction",
                    "$payee$index",
                    """{"date":"2026-${(index + 7).toString().padStart(2, '0')}-03","amount":-$amount,"payee":"$payee"}""",
                )
            }
            repository.load(
                listOf(record("payee", "netflix", """{"name":"Netflix"}""")) +
                    charges("netflix", 1_549, 1_549, 1_549, 1_799) +
                    charges("gym", 4_000, 4_000, 4_000, 4_400) +
                    charges("radio", 900, 900, 900, 900),
            )
            val policy = NotificationPolicy.read(allAlertsOn)
            val format = { minor: Long -> "$$minor" }
            val key = "internal:announced-price-rises:budget"

            suspend fun alert(policy: NotificationPolicy = NotificationPolicy.read(allAlertsOn)) =
                priceRiseAlert(repository, preferences, "budget", "2026-10-10", policy, format)
            assertNull(alert(), "the first look only notes the rises already showing")
            assertEquals("gym@2026-10-03,netflix@2026-10-03", preferences.read()[key])
            assertNull(alert(), "announced once")

            preferences.putValue(key, "gym@2026-10-03")
            val single = alert()!!
            assertEquals(AlertKind.PRICE_RISE, single.kind)
            assertEquals("Subscription price went up", single.title)
            assertEquals("Netflix now costs $1799 a month, up $250.", single.message)

            preferences.putValue(key, "netflix@2026-10-03")
            assertEquals("A subscription costs 10% more now.", alert(policy.copy(hideAmounts = true))?.message)
            preferences.putValue(key, "netflix@2026-10-03")
            assertEquals("••••• costs 10% more now.", alert(policy.copy(hideAmounts = true, hideNames = true))?.message)

            preferences.putValue(key, "")
            assertEquals("2 subscriptions cost more now.", alert()?.message)
            assertEquals("A subscription costs more now.", policy.forBudget(single, encrypted = true).message)
        }

    @Test
    fun priceRiseMessagesNameTheCadence() {
        val policy = NotificationPolicy.read(allAlertsOn)
        val rise =
            app.tandemforactual.data.planning
                .PriceRise(1_000, 1_200, "2026-10-03")
        val messages =
            app.tandemforactual.data.planning.Cadence.entries.map { cadence ->
                val charge =
                    app.tandemforactual.data.planning.RecurringCharge(
                        "p",
                        cadence,
                        1_200,
                        "2026-10-03",
                        "2026-11-03",
                        3,
                        rise,
                        false,
                    )
                priceRiseMessage("Gym", charge, 1, policy) { "$$it" }
            }
        assertEquals(
            listOf("a week", "a month", "a quarter", "a year").map { "Gym now costs $1200 $it, up $200." },
            messages,
        )
    }

    @Test
    fun announcesLargeSpendingOnce() =
        withRepository { repository, preferences ->
            repository.load(
                listOf(
                    record("payee", "shop", """{"name":"Costco"}"""),
                    record("transaction", "big", """{"date":"2026-11-20","amount":-80000,"payee":"shop"}"""),
                    record("transaction", "small", """{"date":"2026-11-20","amount":-100,"payee":"shop"}"""),
                    record("transaction", "old", """{"date":"2026-10-01","amount":-90000}"""),
                    record("transaction", "income", """{"date":"2026-11-20","amount":90000}"""),
                ),
            )
            val policy = NotificationPolicy.read(allAlertsOn)
            val format = { minor: Long -> "$$minor" }
            assertNull(largeTransactionAlert(repository, preferences, "budget", "2026-11-21", policy, format))
            assertEquals("big", preferences.read()["internal:announced-large:budget"])

            preferences.putValue("internal:announced-large:budget", "")
            assertEquals(
                "$80000 at Costco came in.",
                largeTransactionAlert(repository, preferences, "budget", "2026-11-21", policy, format)?.message,
            )
            assertNull(largeTransactionAlert(repository, preferences, "budget", "2026-11-21", policy, format))

            preferences.putValue("internal:announced-large:budget", "")
            assertEquals(
                "A large transaction at Costco came in.",
                largeTransactionAlert(repository, preferences, "budget", "2026-11-21", policy.copy(hideAmounts = true), format)?.message,
            )
            preferences.putValue("internal:announced-large:budget", "")
            assertEquals(
                "A large transaction at ••••• came in.",
                largeTransactionAlert(
                    repository,
                    preferences,
                    "budget",
                    "2026-11-21",
                    policy.copy(hideAmounts = true, hideNames = true),
                    format,
                )?.message,
            )
            preferences.putValue("internal:announced-large:budget", "")
            assertEquals(
                "2 large transactions came in. Open Tandem to check them.",
                largeTransactionAlert(repository, preferences, "budget", "2026-11-21", policy.copy(largeTransactionMinor = 50), format)
                    ?.message,
            )
        }

    @Test
    fun announcesNewUncategorizedTransactionsOnceAfterAFirstLook() =
        withRepository { repository, preferences ->
            val policy = NotificationPolicy.read(allAlertsOn)
            val format = { minor: Long -> "$$minor" }

            suspend fun alert(
                hide: Boolean = false,
                names: Boolean = false,
            ) = uncategorizedAlert(
                repository,
                preferences,
                "budget",
                "2026-11-21",
                policy.copy(hideAmounts = hide, hideNames = names),
                NOON,
                format,
            )
            val key = "internal:announced-uncategorized:budget"
            repository.load(
                listOf(
                    record("account", "checking", """{"name":"Checking"}"""),
                    record("account", "loan", """{"name":"Loan","offbudget":true}"""),
                    record("payee", "shop", """{"name":"Costco"}"""),
                    record("transaction", "fresh", """{"date":"2026-11-20","amount":-1200,"account":"checking","payee":"shop"}"""),
                    record("transaction", "nopayee", """{"date":"2026-11-21","amount":-7,"account":"checking"}"""),
                    record("transaction", "sorted", """{"date":"2026-11-20","amount":-1,"account":"checking","category":"food"}"""),
                    record("transaction", "offbudget", """{"date":"2026-11-20","amount":-1,"account":"loan"}"""),
                    record("payee", "to-savings", """{"name":"Savings","transfer_acct":"savings"}"""),
                    record("payee", "to-loan", """{"name":"Loan","transfer_acct":"loan"}"""),
                    record("transaction", "moved", """{"date":"2026-11-20","amount":-1,"account":"checking","payee":"to-savings"}"""),
                    record("transaction", "paid", """{"date":"2026-11-19","amount":-3,"account":"checking","payee":"to-loan"}"""),
                    record("transaction", "split", """{"date":"2026-11-20","amount":-1,"account":"checking","isParent":true}"""),
                    record("transaction", "old", """{"date":"2026-10-01","amount":-1,"account":"checking"}"""),
                ),
            )
            assertNull(alert(), "the first look only notes what is already waiting")
            assertEquals("nopayee,fresh,paid", preferences.read()[key], "a transfer to an off-budget account needs a category too")
            assertNull(alert(), "announced once")

            preferences.putValue(key, "nopayee,paid")
            val single = alert()!!
            assertEquals(AlertKind.UNCATEGORIZED, single.kind)
            assertEquals("New transaction to categorize", single.title)
            assertEquals("$1200 at Costco needs a category.", single.message)
            preferences.putValue(key, "nopayee,paid")
            assertEquals("A transaction at Costco needs a category.", alert(hide = true)?.message)
            preferences.putValue(key, "nopayee,paid")
            assertEquals("A transaction at ••••• needs a category.", alert(hide = true, names = true)?.message)
            preferences.putValue(key, "fresh,paid")
            assertEquals("$7 needs a category.", alert()?.message)
            preferences.putValue(key, "tandem:00000000-0000-4000-8000-000000000001")
            assertNull(alert(), "a list an earlier version stored starts over")
            assertEquals("nopayee,fresh,paid", preferences.read()[key])
            preferences.putValue(key, "paid")
            val both = alert()!!
            assertEquals("New transactions to categorize", both.title)
            assertEquals("2 new transactions need a category.", both.message)
        }

    @Test
    fun largeSpendingWithoutPayee() =
        withRepository { repository, preferences ->
            repository.load(listOf(record("transaction", "big", """{"date":"2026-11-20","amount":-80000}""")))
            val policy = NotificationPolicy.read(allAlertsOn)
            preferences.putValue("internal:announced-large:budget", "")
            assertEquals(
                "$80000 came in.",
                largeTransactionAlert(repository, preferences, "budget", "2026-11-21", policy) { "$$it" }?.message,
            )
            preferences.putValue("internal:announced-large:budget", "")
            assertEquals(
                "A large transaction came in.",
                largeTransactionAlert(repository, preferences, "budget", "2026-11-21", policy.copy(hideAmounts = true)) { "$$it" }
                    ?.message,
            )
        }

    @Test
    fun largeSpendingCountsSplitsByTotalAndSkipsTransfers() =
        withRepository { repository, preferences ->
            repository.load(
                listOf(
                    record("payee", "shop", """{"name":"Costco"}"""),
                    record("transaction", "move", """{"date":"2026-11-20","amount":-90000,"transferId":"other"}"""),
                    record("transaction", "costco", """{"date":"2026-11-20","amount":-60000,"payee":"shop","isParent":true}"""),
                    record(
                        "transaction",
                        "line-1",
                        """{"date":"2026-11-20","amount":-55000,"payee":"shop","isChild":true,"parentId":"costco"}""",
                    ),
                    record(
                        "transaction",
                        "line-2",
                        """{"date":"2026-11-20","amount":-5000,"payee":"shop","isChild":true,"parentId":"costco"}""",
                    ),
                ),
            )
            val policy = NotificationPolicy.read(allAlertsOn)
            preferences.putValue("internal:announced-large:budget", "")
            assertEquals(
                "$60000 at Costco came in.",
                largeTransactionAlert(repository, preferences, "budget", "2026-11-21", policy) { "$$it" }?.message,
            )
            assertEquals("costco", preferences.read()["internal:announced-large:budget"])
        }

    @Test
    fun announcesBankFailuresUntilTheyRecover() =
        withRepository { _, preferences ->
            val policy = NotificationPolicy.read(allAlertsOn)
            assertEquals(
                "Checking couldn’t sync with its bank. Open Bank connections to fix it.",
                bankSyncFailureAlert(preferences, "budget", listOf("Checking"), policy, NOON)?.message,
            )
            assertNull(bankSyncFailureAlert(preferences, "budget", listOf("Checking"), policy, NOON))
            assertEquals(
                "2 accounts couldn’t sync with their banks. Open Bank connections to fix them.",
                bankSyncFailureAlert(preferences, "budget", listOf("Checking", "Savings", "Card"), policy, NOON)?.message,
            )
            assertNull(bankSyncFailureAlert(preferences, "budget", emptyList(), policy, NOON))
            assertEquals(
                "••••• couldn’t sync with its bank. Open Bank connections to fix it.",
                bankSyncFailureAlert(preferences, "budget", listOf("Checking"), policy.copy(hideNames = true), NOON)?.message,
            )
            assertNull(bankSyncFailureAlert(preferences, "budget", emptyList(), policy, NOON))
            assertEquals(AlertKind.BANK_SYNC_FAILURE, bankSyncFailureAlert(preferences, "budget", listOf("Checking"), policy, NOON)?.kind)
        }

    @Test
    fun holdsNewUncategorizedTransactionsUntilQuietHoursEnd() =
        withRepository { repository, preferences ->
            val night = NotificationPolicy.read(allAlertsOn + mapOf(NotificationPolicy.QUIET_HOURS to "1320-420"))
            val key = "internal:announced-uncategorized:budget"

            suspend fun alert(
                minute: Int,
                policy: NotificationPolicy = night,
            ) = uncategorizedAlert(repository, preferences, "budget", "2026-11-21", policy, minute) { "$$it" }
            repository.load(
                listOf(
                    record("transaction", "seen", """{"date":"2026-11-20","amount":-5}"""),
                    record("transaction", "fresh", """{"date":"2026-11-21","amount":-1200}"""),
                ),
            )
            preferences.putValue(key, "seen,gone")
            assertNull(alert(23 * 60), "silent during quiet hours")
            assertEquals("seen", preferences.read()[key])
            assertNull(alert(60))
            assertEquals("$1200 needs a category.", alert(8 * 60)?.message, "shown once quiet hours end")
            assertNull(alert(8 * 60), "not repeated")
            assertNull(alert(9 * 60))

            preferences.putValue(key, "seen")
            assertNull(alert(NOON, night.copy(enabled = emptySet())), "turned off drops it rather than holding it")
            assertEquals("fresh,seen", preferences.read()[key])
            assertNull(alert(NOON))
        }

    @Test
    fun holdsNewBankFailuresUntilQuietHoursEnd() =
        withRepository { _, preferences ->
            val night = NotificationPolicy.read(allAlertsOn + mapOf(NotificationPolicy.QUIET_HOURS to "1320-420"))
            val key = "internal:announced-bank-failures:budget"
            assertNull(bankSyncFailureAlert(preferences, "budget", listOf("Checking"), night, 23 * 60))
            assertEquals("", preferences.read()[key])
            assertEquals(
                "Checking couldn’t sync with its bank. Open Bank connections to fix it.",
                bankSyncFailureAlert(preferences, "budget", listOf("Checking"), night, 8 * 60)?.message,
            )
            assertNull(bankSyncFailureAlert(preferences, "budget", listOf("Checking"), night, 9 * 60), "not repeated")

            assertNull(bankSyncFailureAlert(preferences, "budget", emptyList(), night, 23 * 60), "recovery is still noted")
            assertNull(bankSyncFailureAlert(preferences, "budget", listOf("Checking"), night, 23 * 60))
            assertEquals(AlertKind.BANK_SYNC_FAILURE, bankSyncFailureAlert(preferences, "budget", listOf("Checking"), night, 8 * 60)?.kind)

            val off = night.copy(enabled = emptySet())
            assertNull(bankSyncFailureAlert(preferences, "budget", listOf("Savings"), off, NOON))
            assertEquals("Savings", preferences.read()[key])
            assertNull(bankSyncFailureAlert(preferences, "budget", listOf("Savings"), night, NOON))
        }

    @Test
    fun yearlyReviewReminderIsOncePerBudgetAndCalendarYear() =
        withRepository { _, preferences ->
            assertNull(yearReviewReminderAlert(preferences, "budget", "2026-11-30"))
            val first = assertNotNull(yearReviewReminderAlert(preferences, "budget", "2026-12-01"))
            assertEquals(AlertKind.YEAR_REVIEW, first.kind)
            assertNull(yearReviewReminderAlert(preferences, "budget", "2026-12-26"))
            assertNotNull(yearReviewReminderAlert(preferences, "another-budget", "2026-12-26"))
            assertNotNull(yearReviewReminderAlert(preferences, "budget", "2027-12-01"))
            assertNull(yearReviewReminderAlert(preferences, "budget", "2027-12-31"))
        }
}

private const val NOON = 12 * 60
