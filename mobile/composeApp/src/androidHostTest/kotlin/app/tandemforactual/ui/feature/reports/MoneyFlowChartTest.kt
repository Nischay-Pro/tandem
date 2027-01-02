package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import app.tandemforactual.data.flow.FlowDrill
import app.tandemforactual.data.flow.FlowEntries
import app.tandemforactual.data.flow.FlowEntry
import app.tandemforactual.data.flow.FlowHit
import app.tandemforactual.data.flow.FlowLayer
import app.tandemforactual.data.flow.FlowLink
import app.tandemforactual.data.flow.FlowNode
import app.tandemforactual.data.flow.FlowNodeKind
import app.tandemforactual.data.flow.FlowSort
import app.tandemforactual.data.flow.MoneyFlow
import app.tandemforactual.data.flow.SankeyCard
import app.tandemforactual.data.flow.SankeyCardMeta
import app.tandemforactual.data.flow.SankeyMode
import app.tandemforactual.data.store.BudgetDashboardCard
import app.tandemforactual.data.store.BudgetDisplaySettings
import app.tandemforactual.ui.core.ui.LocalMaskNames
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-w800dp-h1200dp")
class MoneyFlowChartTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val usd = BudgetDisplaySettings("USD", "$", 2, "comma-dot", false, "before", false)

    private fun node(
        id: String,
        kind: FlowNodeKind,
        layer: FlowLayer,
        name: String = "",
        recordId: String? = null,
    ) = FlowNode(id, kind, layer, name, recordId, negative = false, colorKey = recordId, parts = emptyList())

    private val flow =
        MoneyFlow(
            listOf(
                node("payee:salary", FlowNodeKind.PAYEE, FlowLayer.PAYEE, "Salary Co", "salary"),
                node("income", FlowNodeKind.INCOME, FlowLayer.BUDGET),
                node("group:bills", FlowNodeKind.CATEGORY_GROUP, FlowLayer.CATEGORY_GROUP, "Bills", "bills"),
                node("saved", FlowNodeKind.SAVED, FlowLayer.CATEGORY_GROUP),
                node("category:rent", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY, "Rent", "rent"),
            ),
            listOf(
                FlowLink("payee:salary", "income", 300_000L),
                FlowLink("income", "group:bills", 100_000L),
                FlowLink("income", "saved", 200_000L),
                FlowLink("group:bills", "category:rent", 100_000L),
            ),
            entries =
                mapOf(
                    ("payee:salary" to "income") to entries("pay", 300_000L),
                    ("income" to "group:bills") to entries("rent", -100_000L),
                    ("group:bills" to "category:rent") to entries("rent", -100_000L),
                ),
        )

    private fun entries(
        id: String,
        amount: Long,
    ) = listOf(FlowEntry(id, amount)).let { FlowEntries(it, it) }

    private fun show(
        hideAmounts: Boolean = false,
        maskNames: Boolean = false,
        onOpen: (FlowDrill) -> Unit = {},
    ) {
        val format = MoneyFlowFormat(usd, hideAmounts, showPercentages = false)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                CompositionLocalProvider(LocalMaskNames provides maskNames) {
                    var selection by remember { mutableStateOf<FlowHit?>(null) }
                    val words = moneyFlowWords(flow, format)
                    Column {
                        MoneyFlowChart(flow, words, selection, { selection = it }, 320.dp)
                        MoneyFlowSelection(flow, words, selection, format, onOpen)
                    }
                }
            }
        }
    }

    private fun describedAs(prefix: String) =
        SemanticsMatcher("described as $prefix…") { node ->
            node.config
                .getOrNull(SemanticsProperties.ContentDescription)
                .orEmpty()
                .any { it.startsWith(prefix) }
        }

    private fun spokenText(): List<String> =
        composeTestRule
            .onAllNodes(SemanticsMatcher("any node") { true })
            .fetchSemanticsNodes()
            .flatMap { node ->
                node.config
                    .getOrNull(SemanticsProperties.Text)
                    .orEmpty()
                    .map { it.text } +
                    node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
            }

    @Test
    fun everyNodeAndBandIsDescribed() {
        show()

        composeTestRule.onNode(describedAs("Salary Co: $3,000.00")).assertExists()
        composeTestRule.onNode(describedAs("Saved: $2,000.00")).assertExists()
        composeTestRule.onNode(describedAs("Bills to Rent: $1,000.00")).assertExists()
        composeTestRule.onNodeWithText("Tap a node or a band to see its amount and share").assertExists()
    }

    @Test
    @Config(qualifiers = "en-rUS-w320dp-h800dp", fontScale = 2f)
    fun narrowScreensAndLargeTextKeepEveryNodeInsideTheChart() {
        show()

        val chart = composeTestRule.onRoot().fetchSemanticsNode().boundsInRoot
        listOf("Salary Co:", "Income:", "Bills:", "Saved:", "Rent:").forEach { name ->
            val node = composeTestRule.onNode(describedAs(name)).fetchSemanticsNode().boundsInRoot
            assertTrue(node.left >= chart.left && node.top >= chart.top, "$name starts outside the chart")
            assertTrue(node.right <= chart.right && node.bottom <= chart.bottom, "$name ends outside the chart")
        }
        val rent = composeTestRule.onNode(describedAs("Rent:")).fetchSemanticsNode().boundsInRoot
        val salary = composeTestRule.onNode(describedAs("Salary Co:")).fetchSemanticsNode().boundsInRoot
        assertTrue(salary.right <= rent.left, "the first and last columns overlap")
    }

    @Test
    fun hiddenAmountsNeverReachTheScreenOrTalkBack() {
        show(hideAmounts = true)
        composeTestRule.onNode(describedAs("Rent: Amount hidden")).performSemanticsAction(SemanticsActions.OnClick)

        val leaks = spokenText().filter { it.contains("$") }
        assertTrue(leaks.isEmpty(), "amounts shown: $leaks")
    }

    @Test
    fun hiddenNamesAreMasked() {
        show(maskNames = true)

        assertTrue(spokenText().none { it.contains("Salary Co") || it.contains("Rent") })
        composeTestRule.onNode(describedAs("Income: $3,000.00")).assertExists()
    }

    @Test
    fun selectingANodeShowsItsShareAndOpensItsTransactions() {
        val opened = mutableListOf<FlowDrill>()
        show(onOpen = { opened += it })

        composeTestRule.onNode(describedAs("Rent:")).performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("$1,000.00").assertExists()
        composeTestRule.onNodeWithText("View transactions").performClick()

        assertEquals(listOf(listOf("rent") to "Rent"), opened.map { it.ids to it.name })
    }

    @Test
    fun keyboardCanSelectANodeAndABand() {
        show()
        listOf("Rent:", "Bills to Rent:").forEach { description ->
            val target = composeTestRule.onNode(describedAs(description))
            target.performSemanticsAction(SemanticsActions.RequestFocus) { assertTrue(it()) }
            target.performKeyInput {
                keyDown(Key.Enter)
                keyUp(Key.Enter)
            }
            assertEquals(true, target.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Selected))
        }
    }

    @Test
    fun groupsAndTheIncomeHubOpenTheirTransactions() {
        val opened = mutableListOf<FlowDrill>()
        show(onOpen = { opened += it })

        composeTestRule.onNode(describedAs("Bills:")).performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("View transactions").performClick()
        composeTestRule.onNode(describedAs("Income:")).performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("View transactions").performClick()

        assertEquals(listOf(listOf("rent") to "Bills", listOf("pay") to ""), opened.map { it.ids to it.name })
    }

    @Test
    fun incomeAndSpendingTotalsOpenTheirTransactions() {
        val opened = mutableListOf<FlowDrill>()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                MoneyFlowTotals(flow, MoneyFlowFormat(usd, false, showPercentages = false)) { opened += it }
            }
        }

        composeTestRule.onNodeWithText("Income").assertHasClickAction().performClick()
        composeTestRule.onNodeWithText("Spent").assertHasClickAction().performClick()
        composeTestRule.onNodeWithText("Saved").assertHasNoClickAction()

        assertEquals(listOf(listOf("pay"), listOf("rent")), opened.map { it.ids })
    }

    @Test
    fun anAccountShowsItsMoneyInOutAndNetAndOpensEachSide() {
        val opened = mutableListOf<FlowDrill>()
        val accounts =
            MoneyFlow(
                listOf(
                    node("payee:salary", FlowNodeKind.PAYEE, FlowLayer.PAYEE, "Salary Co", "salary"),
                    node("account:a", FlowNodeKind.ACCOUNT, FlowLayer.ACCOUNT, "Checking", "a"),
                    node("group:bills", FlowNodeKind.CATEGORY_GROUP, FlowLayer.CATEGORY_GROUP, "Bills", "bills"),
                ),
                listOf(FlowLink("payee:salary", "account:a", 300_000L), FlowLink("account:a", "group:bills", 100_000L)),
                entries =
                    mapOf(
                        ("payee:salary" to "account:a") to entries("pay", 300_000L),
                        ("account:a" to "group:bills") to entries("rent", -100_000L),
                    ),
            ).withAccountSides()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val format = MoneyFlowFormat(usd, false, showPercentages = false)
                val words = moneyFlowWords(accounts, format)
                MoneyFlowSelection(accounts, words, FlowHit.Node("account:a"), format, { opened += it })
            }
        }

        composeTestRule.onNodeWithText("$2,000.00").assertExists()
        composeTestRule.onNodeWithText("Net").assertHasNoClickAction()
        composeTestRule.onNodeWithText("View transactions").assertDoesNotExist()
        composeTestRule.onNodeWithText("In").assertHasClickAction().performClick()
        composeTestRule.onNodeWithText("Out").assertHasClickAction().performClick()

        assertEquals(listOf(listOf("pay"), listOf("rent")), opened.map { it.ids })
    }

    @Test
    fun totalsHaveNoTransactionsToOpen() {
        show()

        composeTestRule.onNode(describedAs("Saved:")).performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("View transactions").assertDoesNotExist()
        composeTestRule.onNode(describedAs("Saved:")).performSemanticsAction(SemanticsActions.OnClick)
        composeTestRule.onNodeWithText("Tap a node or a band to see its amount and share").assertExists()
    }

    @Test
    fun sankeyCardsDrawTheirFlowOrSayWhyNot() {
        val meta =
            SankeyCardMeta(
                SankeyMode.SPENT,
                15,
                groupBelow = 1.0,
                FlowSort.PER_GROUP,
                showPercentages = true,
                groupAccounts = true,
                showTransfers = false,
                layerFrom = FlowLayer.PAYEE,
                layerTo = FlowLayer.CATEGORY,
                timeFrame = JsonObject(emptyMap()),
                conditions = JsonArray(emptyList()),
                conditionsOp = null,
            )
        val card = BudgetDashboardCard("card", "sankey-card", "Where it went", null, 4, null, meta, null, null, null, null, null)
        val drawn = SankeyCard(meta, flow, "2026-01", "2026-03", "2026-01-01", "2026-03-31", groupedByShare = false)
        val shown = mutableStateOf(drawn)
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                SankeyCardView(card, shown.value, usd, hideAmounts = false) {}
            }
        }

        composeTestRule.onNodeWithText("Where it went").assertExists()
        composeTestRule.onNode(describedAs("Rent:")).assertExists()
        composeTestRule.onNodeWithText("transfers between your accounts", substring = true).assertDoesNotExist()

        composeTestRule.runOnIdle { shown.value = drawn.copy(transfersLeftOut = true) }
        composeTestRule.onNodeWithText("can’t be drawn by your Actual version", substring = true).assertExists()

        composeTestRule.runOnIdle { shown.value = drawn.copy(flow = MoneyFlow(emptyList(), emptyList()), transfersLeftOut = true) }
        composeTestRule.onNodeWithText("can’t be drawn by your Actual version", substring = true).assertExists()
        composeTestRule.onNodeWithText("No data", substring = true).assertDoesNotExist()

        composeTestRule.runOnIdle { shown.value = drawn.copy(flow = null) }
        composeTestRule.onNodeWithText("This card uses a filter Tandem can’t apply yet. See it in Actual.").assertExists()

        val small =
            MoneyFlow(
                listOf(
                    node("income", FlowNodeKind.INCOME, FlowLayer.BUDGET),
                    node("group:bills", FlowNodeKind.CATEGORY_GROUP, FlowLayer.CATEGORY_GROUP, "Bills", "bills"),
                    node("category:rent", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY, "Rent", "rent"),
                    node("category:parking", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY, "Parking", "parking"),
                    node("category:stamps", FlowNodeKind.CATEGORY, FlowLayer.CATEGORY, "Stamps", "stamps"),
                ),
                listOf(
                    FlowLink("income", "group:bills", 100_000L),
                    FlowLink("group:bills", "category:rent", 98_000L),
                    FlowLink("group:bills", "category:parking", 1_500L),
                    FlowLink("group:bills", "category:stamps", 500L),
                ),
            )
        composeTestRule.runOnIdle { shown.value = drawn.copy(flow = small) }
        composeTestRule.onNode(describedAs("Stamps:")).assertDoesNotExist()

        composeTestRule.runOnIdle { shown.value = drawn.copy(flow = small, groupedByShare = true) }
        composeTestRule.onNode(describedAs("Stamps:")).assertExists()
    }
}
