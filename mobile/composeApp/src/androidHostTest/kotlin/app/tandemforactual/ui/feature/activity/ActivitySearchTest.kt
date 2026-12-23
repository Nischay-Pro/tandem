package app.tandemforactual.ui.feature.activity

import androidx.compose.ui.unit.em
import app.tandemforactual.data.actual.extractTagsFromText
import app.tandemforactual.data.database.SearchableBudgetTransaction
import app.tandemforactual.ui.core.TRANSFER
import app.tandemforactual.ui.core.format.MissingNames
import app.tandemforactual.ui.core.format.UiText
import app.tandemforactual.ui.core.format.asUiText
import app.tandemforactual.ui.core.format.formatMonth
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.search.ActivitySearchField
import app.tandemforactual.ui.core.search.ActivitySearchFilter
import app.tandemforactual.ui.core.search.ActivitySearchRecord
import app.tandemforactual.ui.core.search.ActivitySortOrder
import app.tandemforactual.ui.core.search.isActivitySearchMonthId
import app.tandemforactual.ui.core.search.matchesActivitySearch
import app.tandemforactual.ui.core.search.parseActivitySearchAmount
import app.tandemforactual.ui.core.search.parseActivitySearchDatePrefixes
import app.tandemforactual.ui.core.search.prepareActivitySearch
import app.tandemforactual.ui.core.state.TransactionItem
import app.tandemforactual.ui.core.ui.activityAmountAccessibilityDescription
import app.tandemforactual.ui.core.ui.activityAmountAnnotatedString
import app.tandemforactual.ui.core.ui.activityAmountFractionRange
import app.tandemforactual.ui.core.ui.activityTransactionLeading
import app.tandemforactual.ui.core.ui.activityTransactionSubtitle
import app.tandemforactual.ui.core.ui.payeeLeading
import app.tandemforactual.ui.core.ui.transactionCategoryLabel
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.feature.onboarding.cleanServerAddress
import app.tandemforactual.ui.feature.onboarding.serverAddressIsValid
import app.tandemforactual.ui.feature.onboarding.serverAddressMayBeInsecure
import app.tandemforactual.ui.feature.onboarding.signInHttpTransportWarning
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.activity_search_anything_contains
import app.tandemforactual.ui.generated.resources.activity_search_date
import app.tandemforactual.ui.generated.resources.activity_search_income_at_least
import app.tandemforactual.ui.generated.resources.activity_search_notes_contain
import app.tandemforactual.ui.generated.resources.activity_search_spending_is
import app.tandemforactual.ui.generated.resources.setup_public_http_warning
import app.tandemforactual.ui.generated.resources.transaction_row_amount_income
import app.tandemforactual.ui.generated.resources.transaction_row_amount_none
import app.tandemforactual.ui.generated.resources.transaction_row_amount_spending
import com.composables.icons.lucide.ArrowLeftRight
import com.composables.icons.lucide.Lucide
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.InternalResourceApi

class ActivitySearchTest {
    @Test
    fun activityRowsUseOneQuietLineForNoteCategoryAndAccount() {
        val transaction =
            TransactionItem(
                payee = "Corner Market",
                category = "Groceries",
                dateLabel = "May 14, 2026",
                amountMinorUnits = -4_218,
                icon = "C",
                account = "Checking",
                notes = "  Weekly groceries  ",
            )

        assertEquals("Weekly groceries · Groceries · Checking", activityTransactionSubtitle(transaction, showAccount = true, TRANSFER))
        assertEquals("Groceries · Checking", activityTransactionSubtitle(transaction.copy(notes = ""), showAccount = true, TRANSFER))
        assertEquals("Groceries", activityTransactionSubtitle(transaction.copy(notes = ""), showAccount = false, TRANSFER))
    }

    @Test
    fun transfersBetweenBudgetAccountsReadAsTransfersAndOffBudgetOnesKeepTheirCategory() {
        val transfer =
            TransactionItem(
                payee = "Everyday checking",
                category = "Uncategorized",
                dateLabel = "May 14, 2026",
                amountMinorUnits = 120_000,
                icon = "E",
                isTransfer = true,
            )

        assertEquals(TRANSFER, activityTransactionSubtitle(transfer, showAccount = false, TRANSFER))
        assertEquals(
            "Investments",
            activityTransactionSubtitle(transfer.copy(category = "Investments", categoryId = "cat-1"), showAccount = false, TRANSFER),
        )
        assertEquals("Uncategorized", activityTransactionSubtitle(transfer.copy(isTransfer = false), showAccount = false, TRANSFER))
        assertEquals("Uncategorized", activityTransactionSubtitle(transfer.copy(takesCategory = true), showAccount = false, TRANSFER))
    }

    @Test
    fun aSearchResultSaysWhenATransferStillNeedsACategory() {
        val leaving =
            ActivitySearchRecord(
                payee = "Brokerage",
                payeeId = "to-brokerage",
                account = "Checking",
                accountId = "checking",
                category = "Uncategorized",
                categoryId = null,
                notes = "",
                dateIso = "2026-12-20",
                amountMinorUnits = -25_000,
                transfer = true,
                needsCategory = true,
            )

        fun label(record: ActivitySearchRecord) =
            activityTransactionSubtitle(record.toTransactionItem(null, null, todayIso = "2026-12-21"), showAccount = false, TRANSFER)

        assertEquals("Uncategorized", label(leaving))
        assertEquals(TRANSFER, label(leaving.copy(needsCategory = false)))
    }

    @Test
    fun transactionDetailsLabelBudgetTransfersWithoutACategoryAsTransfers() {
        assertEquals(TRANSFER, transactionCategoryLabel("Uncategorized", "", betweenBudgetAccounts = true, TRANSFER))
        assertEquals("Investments", transactionCategoryLabel("Investments", "cat-1", betweenBudgetAccounts = true, TRANSFER))
        assertEquals("Uncategorized", transactionCategoryLabel("Uncategorized", "", betweenBudgetAccounts = false, TRANSFER))
    }

    @Test
    fun activityAmountsKeepDirectionAndRenderSmallerFractionDigits() {
        val amount = activityAmountAnnotatedString("+$1,234.56", fractionDigits = 2)

        assertEquals("+$1,234.56", amount.text)
        assertEquals(8..9, activityAmountFractionRange(amount.text, fractionDigits = 2))
        assertEquals(1, amount.spanStyles.size)
        val fractionStyle = amount.spanStyles.first().item
        assertEquals(0.75.em, fractionStyle.fontSize)
    }

    @Test
    fun activityAmountAccessibilityIncludesDirectionWithoutDependingOnColor() {
        assertEquals(Res.string.transaction_row_amount_income, activityAmountAccessibilityDescription(1_234))
        assertEquals(Res.string.transaction_row_amount_spending, activityAmountAccessibilityDescription(-1_234))
        assertEquals(Res.string.transaction_row_amount_none, activityAmountAccessibilityDescription(0))
    }

    @Test
    fun activityRowsUsePayeeInitialWhenMerchantArtworkIsUnavailable() {
        val transaction =
            TransactionItem(
                payee = "Costco Gas",
                category = "Fuel",
                dateLabel = "May 14, 2026",
                amountMinorUnits = -1_170,
                icon = "C",
            )

        assertEquals(RowLeading.Letter("C"), activityTransactionLeading(transaction))
        assertEquals(RowLeading.Letter("C"), activityTransactionLeading(transaction.copy(icon = "")))
        assertEquals(
            RowLeading.Account("Chase Checking", fallback = Lucide.ArrowLeftRight),
            activityTransactionLeading(transaction.copy(payee = "Chase Checking", isTransfer = true)),
        )
    }

    @OptIn(InternalResourceApi::class)
    @Test
    fun payeesShowTheirMerchantLogoOrInitialNeverTheCategoryTag() {
        val logo = DrawableResource("drawable:test_logo", emptySet())

        assertEquals(RowLeading.Merchant(logo), payeeLeading("Costco", logo))
        assertEquals(RowLeading.Letter("C"), payeeLeading("  costco", null))
        assertEquals(RowLeading.Letter("?"), payeeLeading(" ", null))
    }

    @Test
    fun activityAmountFractionStylingSupportsSuffixCurrencyAndNoFractionCurrencies() {
        assertEquals(7..8, activityAmountFractionRange("-1.234,56\u202fCA$", fractionDigits = 2))
        assertEquals(4..6, activityAmountFractionRange("KD1.234", fractionDigits = 3))
        assertNull(activityAmountFractionRange("¥1,234", fractionDigits = 0))
        assertTrue(activityAmountAnnotatedString("¥1,234", fractionDigits = 0).spanStyles.isEmpty())
    }

    @Test
    fun activityDateHeaderAppearsOnlyAtAdjacentDateBoundaries() {
        assertTrue(shouldShowActivityDateHeader("Nov 5, 2026", null))
        assertFalse(shouldShowActivityDateHeader("Nov 5, 2026", "Nov 5, 2026"))
        assertTrue(shouldShowActivityDateHeader("Nov 6, 2026", "Nov 5, 2026"))
    }

    @Test
    fun searchResultRowsUseTheSharedRelativeDateLabels() {
        val record =
            ActivitySearchRecord(
                payee = "Corner Market",
                payeeId = null,
                account = "Checking",
                accountId = null,
                category = "Groceries",
                categoryId = null,
                notes = "",
                dateIso = "2026-05-14",
                amountMinorUnits = -4_218,
            )

        assertEquals("Today", record.toTransactionItem(null, null, todayIso = "2026-05-14").dateLabel)
        assertEquals(
            "Yesterday",
            record.copy(dateIso = "2026-05-13").toTransactionItem(null, null, todayIso = "2026-05-14").dateLabel,
        )
    }

    @Test
    fun actualHashTagsCanBeFilteredAndCombinedWithOtherFilters() {
        val tagged = record(notes = "hardware run #home #DIY #home")
        val escaped = record(notes = "literal ##not-a-tag")
        val tagFilter = ActivitySearchFilter(ActivitySearchField.TAG, "home", "Tag: #home".asUiText())
        val categoryFilter = ActivitySearchFilter(ActivitySearchField.CATEGORY, "category-groceries", "Category: Groceries".asUiText())
        val dateFilter = ActivitySearchFilter(ActivitySearchField.DATE_RANGE, "2026-05-01..2026-05-31", "Date: May 2026".asUiText())

        assertEquals(listOf("home", "DIY"), extractTagsFromText(tagged.notes))
        assertEquals(emptyList(), extractTagsFromText(escaped.notes))
        assertTrue(matchesActivitySearch(tagged, "tag:home", emptyList()))
        assertFalse(matchesActivitySearch(tagged, "tag:travel", emptyList()))
        assertTrue(matchesActivitySearch(tagged, "", listOf(tagFilter)))
        assertFalse(matchesActivitySearch(escaped, "", listOf(tagFilter)))
        assertTrue(matchesActivitySearch(tagged, "", listOf(tagFilter, categoryFilter, dateFilter)))
        assertTrue(
            activitySearchSuggestions("tag:di", listOf(tagged)).any {
                it.field == ActivitySearchField.TAG && it.value == "DIY"
            },
        )
        assertEquals(listOf("home"), activitySearchSuggestions("#ho", listOf(tagged)).map { it.value })
        assertTrue(activitySearchSuggestions("##ho", listOf(tagged)).none { it.field == ActivitySearchField.TAG })
    }

    @Test
    fun buildsSearchRowsDirectlyFromSlimTransactionProjections() {
        val indexed =
            buildSearchActivityRecords(
                records =
                    listOf(
                        SearchableBudgetTransaction(
                            recordId = "split-parent",
                            recordDate = "2026-05-14",
                            accountId = "account-1",
                            categoryId = null,
                            payeeId = "payee-1",
                            amountMinor = -1_170,
                            notes = "House supplies",
                            cleared = null,
                            reconciled = null,
                            approved = null,
                            matched = null,
                            transfer = false,
                            isParent = true,
                        ),
                        SearchableBudgetTransaction(
                            recordId = "transaction-1",
                            recordDate = "2026-05-14",
                            accountId = "account-1",
                            categoryId = "category-1",
                            payeeId = "payee-1",
                            amountMinor = -1_170,
                            notes = "House supplies",
                            cleared = true,
                            reconciled = false,
                            approved = true,
                            matched = false,
                            transfer = false,
                        ),
                    ),
                accounts = mapOf("account-1" to "Checking"),
                payees = mapOf("payee-1" to "Home Store"),
                categories = mapOf("category-1" to "Home Maintenance"),
                categoryGroups = emptyMap(),
                missing = MissingNames("No payee", "No account", "Deleted payee", "Deleted account", "Deleted category"),
                counted = SearchCounting(emptySet(), emptyMap()),
            )

        assertEquals(listOf("split-parent", "transaction-1"), indexed.map { it.recordId })
        assertEquals("Home Store", indexed.last().payee)
        assertEquals("Checking", indexed.last().account)
        assertEquals("Home Maintenance", indexed.last().category)
        assertEquals("House supplies", indexed.last().notes)
        assertEquals(-1_170L, indexed.last().amountMinorUnits)
        assertEquals(true, indexed.last().cleared)
        assertEquals(false, indexed.last().reconciled)
        assertEquals(true, indexed.last().approved)
        assertEquals(false, indexed.last().matched)
    }

    @Test
    fun rowsWithoutAPayeeOrAccountUseTheGivenNames() {
        val indexed =
            buildSearchActivityRecords(
                records =
                    listOf(
                        SearchableBudgetTransaction(
                            recordId = "transaction-1",
                            recordDate = "2026-05-14",
                            accountId = null,
                            categoryId = null,
                            payeeId = null,
                            amountMinor = -500,
                            notes = null,
                            cleared = null,
                            reconciled = null,
                            approved = null,
                            matched = null,
                            transfer = false,
                        ),
                    ),
                accounts = emptyMap(),
                payees = emptyMap(),
                categories = emptyMap(),
                categoryGroups = emptyMap(),
                missing =
                    MissingNames(
                        "Sans bénéficiaire",
                        "Sans compte",
                        "Bénéficiaire supprimé",
                        "Compte supprimé",
                        "Catégorie supprimée",
                    ),
                counted = SearchCounting(emptySet(), emptyMap()),
            )

        assertEquals("Sans bénéficiaire", indexed.single().payee)
        assertEquals("Sans compte", indexed.single().account)
    }

    @Test
    fun generalSearchOffersRecentMonthFiltersAndKeepsOnlyOneDateFilter() {
        val records =
            listOf(
                record(date = "2026-05-14"),
                record(date = "2025-12-14"),
                record(date = "2026-04-14"),
                record(date = "2024-08-14"),
            )
        val monthFilters = recentActivitySearchMonthFilters(records)
        val category = ActivitySearchFilter(ActivitySearchField.CATEGORY, "rent", "Category: Rent".asUiText())
        val may = monthFilters.first { it.value == "2026-05" }
        val april = monthFilters.first { it.value == "2026-04" }
        val filters = toggleActivitySearchFilter(listOf(category, may), april)

        assertEquals(listOf("2026-05", "2026-04", "2025-12"), monthFilters.map { it.value })
        assertEquals(listOf(category, april), filters)
        assertEquals(listOf(category), toggleActivitySearchFilter(filters, april))
        assertFalse(isActivitySearchMonthId("2026-13"))
    }

    @Test
    fun generalSearchMatchesPartialIsoDatesButDoesNotFuzzyMatchTypos() {
        val november = record(date = "2026-11-06")

        assertTrue(matchesActivitySearch(november, "2026-11", emptyList()))
        assertTrue(matchesActivitySearch(november, "11/6/26", emptyList()))
        assertFalse(matchesActivitySearch(november, "Noveber 6", emptyList()))
        assertEquals(listOf("2026-11-06"), parseActivitySearchDatePrefixes("11/6/26"))
        assertTrue(parseActivitySearchDatePrefixes("11/31/26").isEmpty())
        assertTrue(
            activitySearchSuggestions("Nov", listOf(november)).any {
                it.field == ActivitySearchField.DATE_MONTH && it.value == "2026-11"
            },
        )
        assertTrue(
            activitySearchSuggestions("11/6/26", listOf(november)).any {
                it.field == ActivitySearchField.DATE_ON && it.value == "2026-11-06"
            },
        )
    }

    @Test
    fun generalSearchAcceptsDatePrefixesMonthNamesAndCommonDateFormats() {
        val november = record(date = "2026-11-06")
        val january = record(date = "2026-01-12")
        val januaryThirteenth = record(date = "2026-01-13")

        listOf("Date: November 2026", "November 2026", "Nov 2026", "11/2026", "2026-11")
            .forEach { query -> assertTrue(matchesActivitySearch(november, query, emptyList()), query) }
        listOf(
            "01/12/2026",
            "2026-01-12",
            "2026/01/12",
            "1-12-2026",
            "January 12, 2026",
            "Jan. 12, 2026",
            "12 January 2026",
        ).forEach { query -> assertTrue(matchesActivitySearch(january, query, emptyList()), query) }
        assertTrue(matchesActivitySearch(januaryThirteenth, "13/01/2026", emptyList()))
        assertTrue(matchesActivitySearch(january, "12.01.2026", emptyList()))
        assertFalse(matchesActivitySearch(november, "Date: Noveber 2026", emptyList()))

        val monthSuggestion = activitySearchSuggestions("Date: November 2026", listOf(november)).single()
        assertEquals(ActivitySearchField.DATE_MONTH, monthSuggestion.field)
        assertEquals("2026-11", monthSuggestion.value)
        assertEquals(uiText(Res.string.activity_search_date, formatMonth(2026, 11)), monthSuggestion.label)
    }

    @Test
    fun generalSearchSupportsInclusiveDateRangesAndCommonRangeSeparators() {
        val januaryFirst = record(date = "2026-01-01")
        val januaryThirtyFirst = record(date = "2026-01-31")
        val februaryFirst = record(date = "2026-02-01")
        val queries =
            listOf(
                "Date: 1/1/2026 to 1/31/2026",
                "between 01/01/2026 and 01/31/2026",
                "2026-01-01..2026-01-31",
                "Jan 1 - Jan 31, 2026",
            )

        queries.forEach { query ->
            assertTrue(matchesActivitySearch(januaryFirst, query, emptyList()), query)
            assertTrue(matchesActivitySearch(januaryThirtyFirst, query, emptyList()), query)
            assertFalse(matchesActivitySearch(februaryFirst, query, emptyList()), query)
        }
        assertTrue(matchesActivitySearch(februaryFirst, "between January 2026 and February 2026", emptyList()))
    }

    @Test
    fun aMonthNameAlsoFindsPayeesAndNotesWithThatName() {
        val mayPayee = record(payee = "May Bakery", date = "2026-11-06")
        val decemberNote = record(notes = "Dec rent", date = "2026-03-01")
        val mayDate = record(date = "2026-05-02")
        val other = record(date = "2026-11-06")

        assertTrue(matchesActivitySearch(mayPayee, "May", emptyList()))
        assertTrue(matchesActivitySearch(mayDate, "May", emptyList()))
        assertFalse(matchesActivitySearch(other, "May", emptyList()))
        assertTrue(matchesActivitySearch(decemberNote, "dec", emptyList()))
        assertFalse(matchesActivitySearch(mayPayee, "Date: May", emptyList()))
        assertTrue(matchesActivitySearch(mayDate, "Date: May", emptyList()))
    }

    @Test
    fun rangesWithOneYearCanCrossNewYear() {
        val december = record(date = "2026-12-20")
        val january = record(date = "2027-01-10")
        val november = record(date = "2026-11-30")

        listOf("Dec 15 - Jan 15 2027", "Dec 15 2026 - Jan 15").forEach { query ->
            assertTrue(matchesActivitySearch(december, query, emptyList()), query)
            assertTrue(matchesActivitySearch(january, query, emptyList()), query)
            assertFalse(matchesActivitySearch(november, query, emptyList()), query)
        }
        assertFalse(matchesActivitySearch(january, "Jan 20 - Jan 15 2027", emptyList()))
    }

    @Test
    fun dateQuickFilterShowsMinusWhenItsMonthIsCoveredByAnActiveDateRange() {
        val november = recentActivitySearchMonthFilters(listOf(record(date = "2026-11-06"))).single()
        val dateRange =
            ActivitySearchFilter(
                ActivitySearchField.DATE_RANGE,
                "2026-11-01..2026-11-30",
                "Date: November 2026".asUiText(),
            )

        assertTrue(isActivitySearchFilterActive(listOf(dateRange), november))
        assertFalse(isActivitySearchFilterActive(emptyList(), november))
        assertEquals(emptyList(), toggleActivitySearchFilter(listOf(dateRange), november))
    }

    @Test
    fun activitySearchSortsByDateAmountAndPayee() {
        val records =
            listOf(
                record(payee = "Target", date = "2026-01-01", amount = -4_000),
                record(payee = "Costco", date = "2026-01-03", amount = -12_000),
                record(payee = "Walmart", date = "2026-01-02", amount = 20_000),
            )
        val indices = records.indices.toList()

        assertEquals(listOf(1, 2, 0), sortActivitySearchIndices(indices, records, ActivitySortOrder.NEWEST_FIRST))
        assertEquals(listOf(0, 2, 1), sortActivitySearchIndices(indices, records, ActivitySortOrder.OLDEST_FIRST))
        assertEquals(listOf(2, 1, 0), sortActivitySearchIndices(indices, records, ActivitySortOrder.AMOUNT_HIGH_TO_LOW))
        assertEquals(listOf(0, 1, 2), sortActivitySearchIndices(indices, records, ActivitySortOrder.AMOUNT_LOW_TO_HIGH))
        assertEquals(listOf(1, 0, 2), sortActivitySearchIndices(indices, records, ActivitySortOrder.PAYEE_A_TO_Z))
        assertEquals(listOf(1, 0), sortActivitySearchIndices(listOf(0, 5, 1), records.take(2), ActivitySortOrder.PAYEE_A_TO_Z))
    }

    @Test
    fun activityListReusesItsSortedRowsAfterReturningFromAnotherScreen() {
        val transactions =
            listOf(
                TransactionItem("Target", "", "Jan 1", -4_000, "", dateIso = "2026-01-01"),
                TransactionItem("Costco", "", "Jan 3", -12_000, "", dateIso = "2026-01-03"),
                TransactionItem("Walmart", "", "Jan 2", 20_000, "", dateIso = "2026-01-02"),
            )
        val cache = ActivityTransactionSortCache()
        val sorted = sortActivityTransactions(transactions, ActivitySortOrder.OLDEST_FIRST)

        assertEquals(listOf("Target", "Walmart", "Costco"), sorted.map { it.payee })
        assertNull(cache.get("budget-1", transactions, ActivitySortOrder.OLDEST_FIRST))
        cache.put("budget-1", transactions, ActivitySortOrder.OLDEST_FIRST, sorted)
        assertSame(sorted, cache.get("budget-1", transactions, ActivitySortOrder.OLDEST_FIRST))
        assertNull(cache.get("budget-2", transactions, ActivitySortOrder.OLDEST_FIRST))
    }

    @Test
    fun categoryAndMonthFiltersCombineForCategoryActivity() {
        val groceriesMay = record(category = "Groceries", categoryId = "cat-grocery", date = "2026-05-14")
        val groceriesApril = record(category = "Groceries", categoryId = "cat-grocery", date = "2026-04-14")
        val rentMay = record(category = "Rent", categoryId = "cat-rent", date = "2026-05-01")
        val filters =
            listOf(
                ActivitySearchFilter(ActivitySearchField.CATEGORY, "cat-grocery", "Category: Groceries".asUiText()),
                ActivitySearchFilter(ActivitySearchField.DATE_MONTH, "2026-05", "Date: May 2026".asUiText()),
            )

        assertTrue(matchesActivitySearch(groceriesMay, "", filters))
        assertFalse(matchesActivitySearch(groceriesApril, "", filters))
        assertFalse(matchesActivitySearch(rentMay, "", filters))
    }

    @Test
    fun searchDetectsTextDateAndAmountRefinements() {
        val record = record(payee = "Target", date = "2026-05-14", amount = -5_000)

        val textSuggestions = activitySearchSuggestions("Tar", listOf(record))
        val anything = uiText(Res.string.activity_search_anything_contains, "Tar")
        assertTrue(textSuggestions.any { it.field == ActivitySearchField.ANY_CONTAINS && it.label == anything })
        assertTrue(textSuggestions.any { it.field == ActivitySearchField.PAYEE_CONTAINS })
        assertTrue(activitySearchSuggestions("2026-05", listOf(record)).any { it.field == ActivitySearchField.DATE_MONTH })
        assertTrue(activitySearchSuggestions("May", listOf(record)).any { it.field == ActivitySearchField.DATE_MONTH })
        assertTrue(activitySearchSuggestions("50", listOf(record)).any { it.field == ActivitySearchField.OUTFLOW_IS })
        assertTrue(activitySearchSuggestions("50", listOf(record)).any { it.field == ActivitySearchField.INFLOW_AT_LEAST })
    }

    @Test
    fun amountSearchSupportsCurrencyAndGroupingSeparators() {
        assertEquals(5_000L, parseActivitySearchAmount("$50.00"))
        assertEquals(123_456L, parseActivitySearchAmount("1,234.56 USD", "USD"))
        assertEquals(123_456L, parseActivitySearchAmount("1.234,56 EUR", "EUR"))
        assertEquals(5_000L, parseActivitySearchAmount("50,00 CAD", "CAD"))
        assertEquals(5_000L, parseActivitySearchAmount("USD 50", "USD"))
        assertEquals(75L, parseActivitySearchAmount(".75"))
    }

    @Test
    fun amountSearchReadsTheHundredthsActualStoresForEveryCurrency() {
        val yenPurchase = record(amount = -150_000)
        assertEquals(150_000L, parseActivitySearchAmount("1,500", "JPY", "comma-dot"))
        assertEquals(150_000L, parseActivitySearchAmount("¥1500", "JPY"))
        assertEquals(150_000L, parseActivitySearchAmount("1.500", "JPY", "dot-comma"))
        assertTrue(matchesActivitySearch(yenPurchase, prepareActivitySearch("1,500", emptyList(), "JPY", "comma-dot")))
        assertFalse(matchesActivitySearch(yenPurchase, prepareActivitySearch("15", emptyList(), "JPY", "comma-dot")))
        val spending =
            activitySearchSuggestions("1,500", listOf(yenPurchase), "JPY", "comma-dot")
                .first { it.field == ActivitySearchField.OUTFLOW_IS }
        assertTrue(matchesActivitySearch(yenPurchase, "", listOf(spending)))
    }

    @Test
    fun amountSearchUsesTheBudgetDecimalMarkForAThreeDigitGroup() {
        assertEquals(123_400L, parseActivitySearchAmount("1.234", "EUR", "dot-comma"))
        assertEquals(123_400L, parseActivitySearchAmount("1,234"))
        assertNull(parseActivitySearchAmount("1.234", "USD", "comma-dot"))
        assertEquals(123_450L, parseActivitySearchAmount("1'234.50", "CHF", "apostrophe-dot"))
        assertEquals(123_450L, parseActivitySearchAmount("CHF 1’234.50", "CHF", "apostrophe-dot"))
        assertEquals(4_590L, parseActivitySearchAmount("R$ 45,90", "BRL", "dot-comma"))
        assertEquals(123_456L, parseActivitySearchAmount("1 234,56", "EUR", "space-comma"))
        assertEquals(1_200L, parseActivitySearchAmount("12."))
    }

    @Test
    fun wordsThatContainThreeLettersAreNotTreatedAsCurrencyCodes() {
        assertNull(parseActivitySearchAmount("Gas 20", "USD"))
        assertNull(parseActivitySearchAmount("mar 2026", "USD"))
    }

    @Test
    fun suggestionsUseTheAppTermsForNotesSpendingAndIncome() {
        val labels = activitySearchSuggestions("12", listOf(record())).map(ActivitySearchFilter::label)

        assertTrue(uiText(Res.string.activity_search_notes_contain, "12") in labels)
        assertTrue(labels.any { (it as? UiText.Resource)?.resource == Res.string.activity_search_spending_is })
        assertTrue(labels.any { (it as? UiText.Resource)?.resource == Res.string.activity_search_income_at_least })
    }

    @Test
    fun searchIgnoresAccentsInPayeesNotesAndCategoriesAsActualDoes() {
        val cafe = record(payee = "Café Ñandú")
        val bakery = record(payee = "Straße Bäckerei")
        listOf("cafe", "NANDU", "café").forEach { query ->
            assertTrue(matchesActivitySearch(cafe, query, emptyList()), query)
            listOf(ActivitySearchField.ANY_CONTAINS, ActivitySearchField.PAYEE_CONTAINS).forEach { field ->
                val contains = ActivitySearchFilter(field, query, query.asUiText())
                assertTrue(matchesActivitySearch(cafe, "", listOf(contains)), "$field $query")
                assertFalse(matchesActivitySearch(bakery, "", listOf(contains)), "$field $query")
            }
        }
        assertTrue(matchesActivitySearch(bakery, "strasse", emptyList()))
        val noted = cafe.copy(notes = "Crème brûlée", category = "Épicerie")
        val notes = ActivitySearchFilter(ActivitySearchField.NOTES_CONTAIN, "creme brulee", "creme brulee".asUiText())
        assertTrue(matchesActivitySearch(noted, "", listOf(notes)))
        assertTrue(matchesActivitySearch(noted, "epicerie", emptyList()))
    }

    @Test
    fun preparedSearchNormalizesQueryAndParsesFilterAmountsOnce() {
        val transaction = record(payee = "Panera Bread", amount = -5_000)
        val outflow = ActivitySearchFilter(ActivitySearchField.OUTFLOW_IS, "5000", "Outflow is $50.00".asUiText())
        val prepared = prepareActivitySearch("  PANERA  ", listOf(outflow))

        assertEquals("panera", prepared.normalizedQuery)
        assertEquals(5_000L, prepared.filters.single().expectedAmount)
        assertTrue(matchesActivitySearch(transaction, prepared))
    }

    @Test
    fun amountBoundsSeparateInflowsAndOutflows() {
        val expense = record(amount = -12_000)
        val income = record(amount = 12_000)
        val atLeastTen = ActivitySearchFilter(ActivitySearchField.OUTFLOW_AT_LEAST, "1000", "Outflow ≥ $10.00".asUiText())
        val exactIncome = ActivitySearchFilter(ActivitySearchField.INFLOW_IS, "12000", "Inflow is $120.00".asUiText())

        assertTrue(matchesActivitySearch(expense, "", listOf(atLeastTen)))
        assertFalse(matchesActivitySearch(income, "", listOf(atLeastTen)))
        assertTrue(matchesActivitySearch(income, "", listOf(exactIncome)))
    }

    @Test
    fun clearedAndReconciledFiltersUseActualsSeparateFlags() {
        val clearedOnly = record(cleared = true, reconciled = false)
        val uncleared = record(cleared = false, reconciled = false)
        val reconciled = record(cleared = true, reconciled = true)

        assertTrue(matchesActivitySearch(clearedOnly, "", listOf(filter(ActivitySearchField.CLEARED))))
        assertTrue(matchesActivitySearch(reconciled, "", listOf(filter(ActivitySearchField.CLEARED))))
        assertFalse(matchesActivitySearch(uncleared, "", listOf(filter(ActivitySearchField.CLEARED))))
        assertTrue(matchesActivitySearch(uncleared, "", listOf(filter(ActivitySearchField.UNCLEARED))))
        assertTrue(matchesActivitySearch(reconciled, "", listOf(filter(ActivitySearchField.RECONCILED))))
        assertFalse(matchesActivitySearch(clearedOnly, "", listOf(filter(ActivitySearchField.RECONCILED))))
        assertTrue(matchesActivitySearch(clearedOnly, "", listOf(filter(ActivitySearchField.UNRECONCILED))))
        assertFalse(matchesActivitySearch(reconciled, "", listOf(filter(ActivitySearchField.UNRECONCILED))))
    }

    @Test
    fun serverAddressWarningMatchesTheCleartextHostPolicy() {
        assertFalse(serverAddressMayBeInsecure("https://budget.example.com"))
        assertFalse(serverAddressMayBeInsecure("www.example.com"))
        assertFalse(serverAddressMayBeInsecure("http://192.168.1.40:5006"))
        assertFalse(serverAddressMayBeInsecure("http://10.0.0.12"))
        assertFalse(serverAddressMayBeInsecure("http://[fd12::1]:19753"))
        assertFalse(serverAddressMayBeInsecure("http://localhost:19753"))
        assertTrue(serverAddressMayBeInsecure("http://1.1.1.1"))
        assertTrue(serverAddressMayBeInsecure("http://budget.example.com"))
        assertTrue(serverAddressMayBeInsecure("http://tandem.home"))
        assertTrue(serverAddressMayBeInsecure("http://tandem.lan"))
        assertTrue(serverAddressMayBeInsecure("http://actual.local"))
        assertTrue(serverAddressMayBeInsecure("http://fe80"))
    }

    @Test
    fun signInTransportWarningMatchesThePublicHostPolicy() {
        val warning = uiText(Res.string.setup_public_http_warning)

        assertEquals(null, signInHttpTransportWarning("http://192.168.1.40:5006"))
        assertEquals(null, signInHttpTransportWarning("http://10.0.0.12"))
        assertEquals(null, signInHttpTransportWarning("http://[fd12::1]:19753"))
        assertEquals(null, signInHttpTransportWarning("http://localhost:19753"))
        assertEquals(warning, signInHttpTransportWarning("http://budget.example.com"))
        assertEquals(warning, signInHttpTransportWarning("http://tandem.home"))
        assertEquals(warning, signInHttpTransportWarning(" HTTP://1.1.1.1:5006 "))
        assertEquals(null, signInHttpTransportWarning("https://budget.example.com"))
        assertEquals(null, signInHttpTransportWarning(""))
        assertTrue(serverAddressIsValid("http://192.168.1.40:5006"))
    }

    @Test
    fun serverAddressRequiresAUsableHttpAddress() {
        assertFalse(serverAddressIsValid(""))
        assertFalse(serverAddressIsValid("https://"))
        assertFalse(serverAddressIsValid("www.example.com"))
        assertFalse(serverAddressIsValid("https://bad host.example"))
        assertFalse(serverAddressIsValid("https://example.com:70000"))
        assertTrue(serverAddressIsValid("https://tandem.example.com:19753"))
        assertTrue(serverAddressIsValid("http://192.168.1.40:5006"))
        assertTrue(serverAddressIsValid("http://[fd12::1]:19753"))
        assertEquals("", cleanServerAddress("https://budget.example.com"))
        assertEquals("https://my-tandem.home", cleanServerAddress(" https://my-tandem.home "))
    }

    @Test
    fun aMonthNameMatchesOnlyThatMonth() {
        val january = ActivitySearchFilter(ActivitySearchField.DATE_MONTH_OF_YEAR, "1", "January".asUiText())
        val november = ActivitySearchFilter(ActivitySearchField.DATE_MONTH_OF_YEAR, "11", "November".asUiText())
        assertTrue(matchesActivitySearch(record(date = "2026-01-14"), "", listOf(january)))
        assertFalse(matchesActivitySearch(record(date = "2026-05-14"), "", listOf(january)))
        assertFalse(matchesActivitySearch(record(date = "2026-10-14"), "", listOf(january)))
        assertTrue(matchesActivitySearch(record(date = "2026-11-14"), "", listOf(november)))
        assertFalse(matchesActivitySearch(record(date = "2026-12-14"), "", listOf(november)))
    }

    private fun record(
        payee: String = "Market",
        payeeId: String? = null,
        account: String = "Checking",
        accountId: String? = "account-checking",
        category: String = "Groceries",
        categoryId: String? = "category-groceries",
        notes: String = "",
        date: String = "2026-05-14",
        amount: Long = -4_200,
        cleared: Boolean? = null,
        reconciled: Boolean? = null,
    ): ActivitySearchRecord =
        ActivitySearchRecord(
            payee = payee,
            payeeId = payeeId,
            account = account,
            accountId = accountId,
            category = category,
            categoryId = categoryId,
            notes = notes,
            dateIso = date,
            amountMinorUnits = amount,
            cleared = cleared,
            reconciled = reconciled,
        )

    private fun filter(field: ActivitySearchField) = ActivitySearchFilter(field, "", field.name.asUiText())
}
