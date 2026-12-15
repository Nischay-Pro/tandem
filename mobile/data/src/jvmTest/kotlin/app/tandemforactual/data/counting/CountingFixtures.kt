package app.tandemforactual.data.counting

import app.tandemforactual.data.planning.ExchangeRate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

internal fun countingJson(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

internal fun tx(
    id: String,
    amount: Long,
    category: String? = null,
    account: String? = "checking",
    date: String = "2026-12-05",
    transfer: String? = null,
    parent: Boolean = false,
    starting: Boolean = false,
) = CountedTransaction(id, account, date, amount, category, transfer, parent, starting)

internal fun account(
    id: String,
    offBudget: Boolean = false,
    closed: Boolean = false,
    accountClass: AccountClass = AccountClass.EVERYDAY,
    currency: String? = null,
) = CountedAccount(id, offBudget, closed, accountClass, currency)

internal fun category(
    id: String,
    income: Boolean = false,
    hidden: Boolean = false,
    startingBalances: Boolean = false,
) = CountedCategory(id, income, hidden, startingBalances)

internal val DEFAULT_ACCOUNTS =
    listOf(
        account("checking"),
        account("savings"),
        account("brokerage", offBudget = true, accountClass = AccountClass.INVESTMENT),
        account("mortgage", offBudget = true, accountClass = AccountClass.DEBT),
    )

internal val DEFAULT_CATEGORIES =
    listOf(
        category("food"),
        category("rent"),
        category("gifts", hidden = true),
        category("salary", income = true),
        category("starting", income = true, startingBalances = true),
    )

internal fun book(
    transactions: List<CountedTransaction>,
    accounts: List<CountedAccount> = DEFAULT_ACCOUNTS,
    categories: List<CountedCategory> = DEFAULT_CATEGORIES,
) = CountingBook(accounts.associateBy { it.id }, categories.associateBy { it.id }, transactions)

internal val DECEMBER = CountingWindow("2026-12-01", "2026-12-31", soFar = false)

internal val USD = CountingCurrency("USD", emptyList())

internal fun rate(
    from: String,
    to: String,
    value: String,
    asOf: String,
) = ExchangeRate(from, to, value, asOf)

internal fun flows(
    transactions: List<CountedTransaction>,
    options: CountingOptions = CountingOptions(),
    window: CountingWindow = DECEMBER,
    accounts: List<CountedAccount> = DEFAULT_ACCOUNTS,
    currency: CountingCurrency = USD,
) = Counting.flows(book(transactions, accounts), window, currency, options)
