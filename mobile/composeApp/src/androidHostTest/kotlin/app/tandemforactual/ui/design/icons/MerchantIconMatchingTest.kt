package app.tandemforactual.ui.design.icons

import app.tandemforactual.data.actual.LinkedAccount
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.ui.core.format.formatDateAtEpochMilliseconds
import app.tandemforactual.ui.core.format.keepTogether
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.state.LiveAccountSummary
import app.tandemforactual.ui.core.state.liveAccountSummaries
import app.tandemforactual.ui.core.ui.accountKindIcon
import app.tandemforactual.ui.core.ui.accountTypeIcon
import app.tandemforactual.ui.design.icons.ConceptIcons
import app.tandemforactual.ui.design.templates.financeIcon
import app.tandemforactual.ui.feature.accounts.accountBalanceAccessibilityDescription
import app.tandemforactual.ui.feature.accounts.accountGroupOrder
import app.tandemforactual.ui.feature.accounts.accountListSubtitle
import app.tandemforactual.ui.feature.accounts.sortAccountsForList
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_balance_negative_a11y
import app.tandemforactual.ui.generated.resources.accounts_balance_unavailable_a11y
import app.tandemforactual.ui.generated.resources.accounts_closed_label
import app.tandemforactual.ui.generated.resources.accounts_subtitle_off_budget
import app.tandemforactual.ui.generated.resources.bank_not_synced_yet
import app.tandemforactual.ui.generated.resources.bank_off_budget
import app.tandemforactual.ui.generated.resources.sync_last_synced_at
import com.composables.icons.lucide.Banknote
import com.composables.icons.lucide.Bitcoin
import com.composables.icons.lucide.CarFront
import com.composables.icons.lucide.Carrot
import com.composables.icons.lucide.ChartNoAxesCombined
import com.composables.icons.lucide.CreditCard
import com.composables.icons.lucide.HandCoins
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Landmark
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.PiggyBank
import com.composables.icons.lucide.Plane
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Shirt
import com.composables.icons.lucide.ShoppingCart
import com.composables.icons.lucide.WalletCards
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class MerchantIconMatchingTest {
    @Test
    fun categoryIconsUseWholeWordsAndSpecificPhrases() {
        assertEquals(Lucide.CarFront, financeIcon("Petrol"))
        assertNull(financeIcon("Carpet cleaning"))
        assertNull(financeIcon("Competition fees"))
        assertNull(financeIcon("Current account"))
        assertEquals(ConceptIcons.account, financeIcon("Accounts"))
        assertNull(financeIcon("Parent loan"))
        assertNull(financeIcon("Different bank"))
        assertNull(financeIcon("Marketing"))
        assertNull(financeIcon("Home Depot"))
        assertEquals(Lucide.ShieldCheck, financeIcon("Home insurance"))
        assertEquals(Lucide.Plane, financeIcon("Flights"))
        assertEquals(Lucide.Shirt, financeIcon("Clothing"))
        assertEquals(Lucide.Carrot, financeIcon("Groceries"))
        assertEquals(Lucide.ShoppingCart, financeIcon("Shopping"))
        assertEquals(Lucide.ShoppingCart, financeIcon("Shopping"))
        assertNull(financeIcon("Marketing"))
    }

    @Test
    fun merchantIconsRequireALeadingAliasAndOnlyAllowStoreNumberSuffixes() {
        val matcher =
            MerchantAliasMatcher<String>().apply {
                add("Target", "target", licensePriority = 0, isTitle = true)
                add("Shell", "shell", licensePriority = 0, isTitle = true)
                add("Amazon", "amazon", licensePriority = 0, isTitle = true)
                add("Uber", "uber", licensePriority = 0, isTitle = true)
                add("Hilton", "hilton", licensePriority = 0, isTitle = true)
                add("Walmart", "walmart", licensePriority = 0, isTitle = true)
                add("Whole Foods", "whole-foods", licensePriority = 0, isTitle = true)
                add("Transfer", "transfer", licensePriority = 0, isTitle = true)
                add("Education", "education", licensePriority = 0, isTitle = true)
                add("Search", "search", licensePriority = 0, isTitle = true)
                add("Mobile", "mobile", licensePriority = 0, isTitle = true)
                add("Metro", "metro", licensePriority = 0, isTitle = true)
                add("Costco", "costco", licensePriority = 0, isTitle = true)
                add("Panera Bread", "panera", licensePriority = 0, isTitle = true)
                add("Panera", "panera", licensePriority = 0, isTitle = false)
                add("REI", "rei", licensePriority = 0, isTitle = true)
                add("REI Co-op", "rei", licensePriority = 0, isTitle = false)
                add("REI Co Op", "rei", licensePriority = 0, isTitle = false)
                supplementaryMerchantAliases["costco"].orEmpty().forEach {
                    add(it, "costco", licensePriority = 0, isTitle = false)
                }
            }

        assertEquals("target", matcher.findPayeeIcon("Target"))
        assertNull(matcher.findPayeeIcon("Target Date Fund Fees"))
        assertNull(matcher.findPayeeIcon("Shell Beach Rentals"))
        assertNull(matcher.findPayeeIcon("Royal Dutch Shell"))
        assertNull(matcher.findPayeeIcon("Amazon Web Services"))
        assertNull(matcher.findPayeeIcon("Amazon Pay refund"))
        assertNull(matcher.findPayeeIcon("Uber One"))
        assertNull(matcher.findPayeeIcon("Paris Hilton"))
        assertNull(matcher.findPayeeIcon("Savings transfer"))
        assertNull(matcher.findPayeeIcon("Education fees"))
        assertNull(matcher.findPayeeIcon("Search history"))
        assertNull(matcher.findPayeeIcon("Mobile service"))
        assertNull(matcher.findPayeeIcon("Metro card"))
        assertEquals("costco", matcher.findPayeeIcon("Costco Gas"))
        assertEquals("costco", matcher.findPayeeIcon("Costco Gas #0463"))
        assertNull(matcher.findPayeeIcon("Costco Gasoline"))
        assertEquals("panera", matcher.findPayeeIcon("Panera Bread"))
        assertEquals("panera", matcher.findPayeeIcon("Panera #0421"))
        assertNull(matcher.findPayeeIcon("Panera Bread Catering"))
        assertEquals("rei", matcher.findPayeeIcon("REI"))
        assertEquals("rei", matcher.findPayeeIcon("REI Co-op Store 31"))
        assertEquals("walmart", matcher.findPayeeIcon("Walmart #1234"))
        assertEquals("walmart", matcher.findPayeeIcon("Walmart location 231"))
        assertEquals("whole-foods", matcher.findPayeeIcon("Whole Foods Store 42"))
        assertEquals("target", matcher.findPayeeIcon("Target"))
        assertNull(matcher.findPayeeIcon("Costco Gasoline"))
    }

    @Test
    fun labelMemoComputesEachLabelOnceAndReplacesCollidingSlots() {
        var computed = 0
        val memo = LabelMemo<Int?>(1)
        val length = { label: String ->
            computed++
            label.length.takeIf { it > 1 }
        }

        assertEquals(3, memo.getOrPut("abc", length))
        assertEquals(3, memo.getOrPut("abc", length))
        assertEquals(1, computed)
        assertNull(memo.getOrPut("a", length))
        assertNull(memo.getOrPut("a", length))
        assertEquals(2, computed)
        assertEquals(3, memo.getOrPut("abc", length))
        assertEquals(3, computed)
    }

    @Test
    fun accountRowsUseTypeIconsAndKnownIssuerArtwork() {
        assertEquals(Lucide.PiggyBank, accountTypeIcon("Household Savings"))
        assertEquals(Lucide.Landmark, accountTypeIcon("Household Checking"))
        assertEquals(Lucide.CreditCard, accountTypeIcon("Rewards Card"))
        assertEquals(Lucide.CreditCard, accountTypeIcon("Savings", AccountKind.CREDIT_CARD))
        assertEquals(Lucide.WalletCards, accountTypeIcon("Primary"))
        assertEquals(
            listOf(
                Lucide.Landmark,
                Lucide.PiggyBank,
                Lucide.CreditCard,
                Lucide.Banknote,
                Lucide.ChartNoAxesCombined,
                Lucide.Hourglass,
                Lucide.Bitcoin,
                Lucide.HandCoins,
                Lucide.House,
                Lucide.WalletCards,
            ),
            AccountKind.entries.map(::accountKindIcon),
        )

        val issuerMatcher =
            MerchantAliasMatcher<String>().apply {
                add("Chase", "chase", licensePriority = 0, isTitle = true)
                add("American Express", "american-express", licensePriority = 0, isTitle = true)
                supplementaryAccountIssuerAliases["american-express"].orEmpty().forEach {
                    add(it, "american-express", licensePriority = 0, isTitle = false)
                }
            }
        assertEquals("chase", issuerMatcher.findAccountIcon("Chase Checking"))
        assertEquals("chase", issuerMatcher.findAccountIcon("Household Checking - JPMorgan Chase"))
        assertEquals("american-express", issuerMatcher.findAccountIcon("Amex Blue Cash"))
        assertNull(issuerMatcher.findAccountIcon("Household Checking"))

        assertTrue(
            accountIssuerSlugs.containsAll(
                setOf("bank-of-america", "chase", "american-express", "barclays", "hdfc-bank", "icici-bank"),
            ),
        )
    }

    @Test
    fun closedAccountsSortAfterEveryOpenAccountGroup() {
        val closedOrder = accountGroupOrder(null)

        assertTrue(AccountKind.entries.all { closedOrder > accountGroupOrder(it) })
        assertEquals(AccountKind.entries.indices.toList(), AccountKind.entries.map(::accountGroupOrder))
    }

    @Test
    fun accountSubtitleShowsBankSyncOnlyForLinkedAccounts() {
        val synced = uiText(Res.string.sync_last_synced_at, keepTogether(formatDateAtEpochMilliseconds(0)))
        val offBudget = LiveAccountSummary("off", "Tracking", 100, AccountKind.INVESTMENT, true)
        val checking = LiveAccountSummary("on", "Checking", 100, AccountKind.BANK, false)
        val linked = LinkedAccount("on", "Checking", "goCardless", "provider-1", "bank-1", "Bank", "2026-01-01", lastSyncMillis = 0)
        assertEquals(uiText(Res.string.bank_off_budget), accountListSubtitle(offBudget, null))
        assertEquals(uiText(Res.string.accounts_subtitle_off_budget, synced), accountListSubtitle(offBudget, linked))
        assertEquals(synced, accountListSubtitle(checking, linked))
        assertEquals(uiText(Res.string.bank_not_synced_yet), accountListSubtitle(checking, linked.copy(lastSyncMillis = null)))
        assertNull(accountListSubtitle(checking, null))
        assertEquals(
            uiText(Res.string.accounts_closed_label),
            accountListSubtitle(LiveAccountSummary("closed", "Closed", 0, AccountKind.SAVINGS, false, closed = true), linked),
        )
    }

    @Test
    fun accountCardsExposeTypeAndSignedBalanceAccessibly() {
        assertEquals(
            uiText(Res.string.accounts_balance_negative_a11y, "-\$315.45"),
            accountBalanceAccessibilityDescription(-31545, "-\$315.45"),
        )
        assertEquals(uiText(Res.string.accounts_balance_unavailable_a11y), accountBalanceAccessibilityDescription(null, "Unavailable"))
    }

    @Test
    fun closedAccountsSortAfterOpenAccountsAndAccountSortOrderIsPreserved() {
        val ordered =
            sortAccountsForList(
                listOf(
                    LiveAccountSummary("closed", "Closed Account", 0, AccountKind.BANK, false, closed = true, sortOrder = 0.0),
                    LiveAccountSummary("later", "Later Checking", 0, AccountKind.BANK, false, sortOrder = 20.0),
                    LiveAccountSummary("earlier", "Earlier Checking", 0, AccountKind.BANK, false, sortOrder = 10.0),
                ),
            )

        assertEquals(listOf("earlier", "later", "closed"), ordered.map { it.id })
        assertEquals(Int.MAX_VALUE, accountGroupOrder(null))
    }

    @Test
    fun accountsFollowActualsSortOrderIncludingFractionalValuesNotTheirNames() {
        val records =
            listOf(
                """{"id":"b","name":"AMEX","type":"checking","sort_order":2048.5}""",
                """{"id":"a","name":"Zeta","type":"checking","sort_order":1024}""",
                """{"id":"c","name":"Bank","type":"checking","sort_order":2048.25}""",
            ).map { json ->
                app.tandemforactual.data.database.BudgetRecordEntity(
                    budgetId = "budget-1",
                    recordType = "account",
                    recordId =
                        Json
                            .parseToJsonElement(json)
                            .jsonObject["id"]!!
                            .jsonPrimitive.content,
                    remoteJson = json,
                    remoteRevision = "r1",
                    localJson = null,
                    localDeleted = false,
                    remoteDeleted = false,
                    syncGeneration = "g1",
                    recordDate = null,
                    accountId = null,
                    categoryId = null,
                    payeeId = null,
                    amountMinor = null,
                    budgetMonth = null,
                    displayName =
                        Json
                            .parseToJsonElement(json)
                            .jsonObject["name"]!!
                            .jsonPrimitive.content,
                )
            }

        val ordered =
            sortAccountsForList(
                liveAccountSummaries(records),
            )

        assertEquals(listOf("a", "c", "b"), ordered.map { it.id })
    }
}
