package app.tandemforactual.data.counting

import app.tandemforactual.data.database.SearchableBudgetTransaction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CountingSourcesTest {
    private fun read(
        transactions: List<String> = emptyList(),
        categories: List<String> = emptyList(),
        groups: List<String> = emptyList(),
        payees: List<String> = emptyList(),
        accounts: List<String> = emptyList(),
        classes: Map<String, AccountClass> = emptyMap(),
        currencies: Map<String, String> = emptyMap(),
    ) = countingBook(
        CountingSources(
            transactions.map(::countingJson),
            categories.map(::countingJson),
            groups.map(::countingJson),
            payees.map(::countingJson),
            accounts.map(::countingJson),
        ),
        classes,
        currencies,
    )

    private fun incomeOf(category: String): Boolean = read(categories = listOf(category)).categories.getValue("c").income

    @Test
    fun aTransactionWhoseAmountHasAnUnclosedQuoteIsLeftOut() {
        val book =
            read(
                transactions =
                    listOf(
                        """{"id":"a","account":"x","date":"2026-11-02","amount":"\"8"}""",
                        """{"id":"b","account":"x","date":"2026-11-02","amount":-500}""",
                    ),
            )

        assertEquals(listOf("b"), book.transactions.map { it.id })
    }

    @Test
    fun theIncomeFlagCountsInEveryEncodingAndSpelling() {
        assertTrue(incomeOf("""{"id":"c","is_income":true}"""))
        assertTrue(incomeOf("""{"id":"c","is_income":1}"""))
        assertTrue(incomeOf("""{"id":"c","is_income":"1"}"""))
        assertTrue(incomeOf("""{"id":"c","is_income":"true"}"""))
        assertTrue(incomeOf("""{"id":"c","isIncome":true}"""))
        assertTrue(incomeOf("""{"id":"c","isIncome":1}"""))
        assertTrue(incomeOf("""{"id":"c","is_income":null,"isIncome":1}"""))
    }

    @Test
    fun aFalseMissingOrUnreadableIncomeFlagIsNotIncome() {
        assertFalse(incomeOf("""{"id":"c","is_income":false}"""))
        assertFalse(incomeOf("""{"id":"c","is_income":0}"""))
        assertFalse(incomeOf("""{"id":"c","isIncome":"0"}"""))
        assertFalse(incomeOf("""{"id":"c","is_income":"yes"}"""))
        assertFalse(incomeOf("""{"id":"c","is_income":null}"""))
        assertFalse(incomeOf("""{"id":"c","is_income":{"nested":true}}"""))
        assertFalse(incomeOf("""{"id":"c"}"""))
    }

    @Test
    fun aCategoryInAnIncomeGroupIsIncomeUnderEveryGroupKey() {
        val book =
            read(
                categories =
                    listOf(
                        """{"id":"a","group":"income"}""",
                        """{"id":"b","cat_group":"income"}""",
                        """{"id":"c","group_id":"income"}""",
                        """{"id":"d","groupId":"income"}""",
                        """{"id":"e","group_id":"bills"}""",
                        """{"id":"f"}""",
                    ),
                groups = listOf("""{"id":"income","is_income":1}""", """{"id":"bills","isIncome":false}""", """{"is_income":true}"""),
            )
        assertEquals(
            setOf("a", "b", "c", "d"),
            book.categories.values
                .filter { it.income }
                .map { it.id }
                .toSet(),
        )
    }

    @Test
    fun aHiddenGroupHidesItsCategories() {
        val book =
            read(
                categories = listOf("""{"id":"a","group_id":"g"}""", """{"id":"b","hidden":1}""", """{"id":"c","group_id":"shown"}"""),
                groups = listOf("""{"id":"g","hidden":true}""", """{"id":"shown","hidden":0}"""),
            )
        assertEquals(listOf(true, true, false), listOf("a", "b", "c").map { book.categories.getValue(it).hidden })
        assertEquals(listOf(false, true, false), listOf("a", "b", "c").map { book.categories.getValue(it).ownHidden })
    }

    @Test
    fun onlyTheIncomeStartingBalancesCategoryIsStartingBalances() {
        val book =
            read(
                categories =
                    listOf(
                        """{"id":"a","name":"Starting Balances","is_income":1}""",
                        """{"id":"b","name":"starting balances","isIncome":true}""",
                        """{"id":"c","name":"Starting Balances"}""",
                        """{"id":"d","is_income":true}""",
                        """{"name":"no id"}""",
                    ),
            )
        assertEquals(listOf(true, true, false, false), listOf("a", "b", "c", "d").map { book.categories.getValue(it).startingBalances })
        assertEquals(4, book.categories.size)
    }

    @Test
    fun accountsReadTheirFlagsAndTandemSettings() {
        val book =
            read(
                accounts =
                    listOf(
                        """{"id":"a","offbudget":1,"closed":true}""",
                        """{"id":"b","offBudget":true,"closed":0}""",
                        """{"id":"c"}""",
                        """{"name":"no id"}""",
                    ),
                classes = mapOf("a" to AccountClass.RETIREMENT),
                currencies = mapOf("b" to "EUR"),
            )
        assertEquals(account("a", offBudget = true, closed = true, accountClass = AccountClass.RETIREMENT), book.accounts["a"])
        assertEquals(account("b", offBudget = true, currency = "EUR"), book.accounts["b"])
        assertEquals(account("c"), book.accounts["c"])
        assertEquals(3, book.accounts.size)
    }

    @Test
    fun accountsAndPayeesFollowActualsListOrder() {
        val book =
            read(
                payees =
                    listOf(
                        """{"id":"p1","name":"bank"}""",
                        """{"id":"p0","name":"Bank"}""",
                        """{"id":"p2","name":"Zoo"}""",
                        """{"id":"t-off","name":"Joint","transfer_acct":"a3"}""",
                        """{"id":"t-late","name":"Joint","transfer_acct":"a2"}""",
                        """{"id":"t-early","name":"Joint","transfer_acct":"a1"}""",
                        """{"id":"t-none"}""",
                    ),
                accounts =
                    listOf(
                        """{"id":"a1","name":"Joint","sort_order":1}""",
                        """{"id":"a2","name":"Joint","sort_order":2}""",
                        """{"id":"a3","name":"Joint","sort_order":0,"offbudget":true}""",
                        """{"id":"a4","name":"Card","sort_order":1}""",
                    ),
            )
        assertEquals(listOf("t-none", "p0", "p1", "p2", "t-early", "t-late", "t-off"), book.payeeIds)
        assertEquals(listOf("a3", "a4", "a1", "a2"), book.accounts.keys.toList())
    }

    @Test
    fun transactionsReadSplitsTransfersAndStartingBalances() {
        val book =
            read(
                transactions =
                    listOf(
                        """{"id":"p","account":"a","date":"2026-12-05","amount":-100,"isParent":true}""",
                        """{"id":"q","account":"a","date":"2026-12-05T00:00:00","amount":-100,"is_parent":1,"category":"food"}""",
                        """{"id":"t1","account":"a","date":"2026-12-05","amount":-50,"payee":"to-b"}""",
                        """{"id":"t2","account":"b","date":"2026-12-05","amount":50,"transferId":"t3"}""",
                        """{"id":"t3","account":"c","date":"2026-12-05","amount":-50,"transfer_id":"missing"}""",
                        """{"id":"s1","account":"a","date":"2026-12-01","amount":900,"startingBalance":true}""",
                        """{"id":"s2","account":"a","date":"2026-12-01","amount":900,"starting_balance_flag":1}""",
                        """{"id":"s3","account":"a","date":"2026-12-01","amount":900,"payee":"opening"}""",
                        """{"id":"x","account":"a","date":"2026-12-01","amount":1,"payee":"shop"}""",
                    ),
                payees =
                    listOf(
                        """{"id":"to-b","name":"","transfer_acct":"b"}""",
                        """{"id":"opening","name":"Starting Balance"}""",
                        """{"id":"shop","name":"Shop"}""",
                        """{"name":"no id"}""",
                    ),
            )
        val byId = book.transactions.associateBy { it.id }
        assertEquals(tx("p", -100, account = "a", parent = true), byId["p"])
        assertEquals(tx("q", -100, "food", account = "a", parent = true), byId["q"])
        assertEquals("b", byId.getValue("t1").transferAccountId)
        assertEquals("c", byId.getValue("t2").transferAccountId)
        assertEquals(null, byId.getValue("t3").transferAccountId)
        assertEquals(listOf(true, true, true, false), listOf("s1", "s2", "s3", "x").map { byId.getValue(it).startingBalance })
    }

    @Test
    fun unreadableTransactionsAreSkipped() {
        val book =
            read(
                transactions =
                    listOf(
                        """{"account":"a","date":"2026-12-05","amount":-1}""",
                        """{"id":"a","account":"a","date":"2026-12","amount":-1}""",
                        """{"id":"b","account":"a","amount":-1}""",
                        """{"id":"c","account":"a","date":"2026-12-05"}""",
                        """{"id":"d","account":"a","date":"2026-12-05","amount":"lots"}""",
                        """{"id":"e","date":"2026-12-05","amount":-1}""",
                    ),
            )
        assertEquals(listOf(tx("e", -1, account = null)), book.transactions)
    }

    @Test
    fun aNumericIncomeFlagCountsAsIncomeInFlows() {
        val book =
            read(
                transactions =
                    listOf(
                        """{"id":"pay","account":"a","date":"2026-12-05","amount":300000,"category":"salary"}""",
                        """{"id":"bonus","account":"a","date":"2026-12-06","amount":5000,"category":"bonus"}""",
                        """{"id":"food","account":"a","date":"2026-12-07","amount":-2000,"category":"food"}""",
                    ),
                categories =
                    listOf(
                        """{"id":"salary","is_income":1,"group_id":"g-income"}""",
                        """{"id":"bonus","isIncome":1,"cat_group":"g-income"}""",
                        """{"id":"food","is_income":0,"group_id":"g-bills"}""",
                    ),
                groups = listOf("""{"id":"g-income","is_income":1}""", """{"id":"g-bills","is_income":0}"""),
                accounts = listOf("""{"id":"a","offbudget":0}"""),
            )
        val result = Counting.flows(book, DECEMBER, USD, CountingOptions())
        assertEquals(305_000, result.incomeMinor)
        assertEquals(2_000, result.spendingMinor)
    }

    @Test
    fun storedRowsReadTheirTransferAndStartingBalanceFromThePayee() {
        val sources =
            CountingSources(
                emptyList(),
                emptyList(),
                emptyList(),
                listOf(
                    """{"id":"toSavings","transfer_acct":"savings"}""",
                    """{"id":"opening","name":"Starting Balance"}""",
                ).map(::countingJson),
                listOf("""{"id":"checking"}""").map(::countingJson),
            )

        fun stored(
            id: String,
            payee: String?,
            date: String? = "2026-12-05T10:00:00",
            amount: Long? = -500,
        ) = SearchableBudgetTransaction(
            id,
            date,
            "checking",
            null,
            payee,
            amount,
            null,
            null,
            null,
            null,
            null,
            null,
            isParent =
                id == "parent",
        )
        val book =
            countingBook(
                listOf(
                    stored("move", "toSavings"),
                    stored("open", "opening"),
                    stored("parent", null),
                    stored("undated", null, date = "2026"),
                    stored("noAmount", null, amount = null),
                ),
                sources,
                emptyMap(),
                emptyMap(),
            )
        assertEquals(
            listOf(
                CountedTransaction("move", "checking", "2026-12-05", -500, null, "savings", false, false, payeeId = "toSavings"),
                CountedTransaction("open", "checking", "2026-12-05", -500, null, null, false, startingBalance = true, payeeId = "opening"),
                CountedTransaction("parent", "checking", "2026-12-05", -500, null, null, isParent = true, startingBalance = false),
            ),
            book.transactions,
        )
    }
}
