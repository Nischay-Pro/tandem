package app.tandemforactual.ui.feature.sync

import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.tandemforactual.data.actual.ChangeSet
import app.tandemforactual.data.actual.CrdtValue
import app.tandemforactual.data.actual.FieldChange
import app.tandemforactual.data.actual.RowChange
import app.tandemforactual.data.orders.OrderColumnMapping
import app.tandemforactual.data.orders.RetailOrder
import app.tandemforactual.data.planning.CryptoHolding
import app.tandemforactual.data.planning.CustomPaymentFormat
import app.tandemforactual.data.planning.CustomReport
import app.tandemforactual.data.planning.DeviceName
import app.tandemforactual.data.planning.ExchangeRate
import app.tandemforactual.data.planning.Holding
import app.tandemforactual.data.planning.Reimbursement
import app.tandemforactual.data.planning.SavedSearch
import app.tandemforactual.data.planning.SavingsGoal
import app.tandemforactual.data.planning.SharedBill
import app.tandemforactual.data.planning.TransactionTemplate
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** With names hidden, a change's details and title show no name, tag or note, whatever kind of record changed. */
@RunWith(RobolectricTestRunner::class)
class HideNamesChangeDetailsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val planning =
        mapOf(
            SavingsGoal.TYPE to listOf("name"),
            SharedBill.TYPE to listOf("name", "tag"),
            Reimbursement.TYPE to listOf("from", "description"),
            DeviceName.TYPE to listOf("name"),
            CustomPaymentFormat.TYPE to listOf("name", "pattern", "sample"),
            SavedSearch.TYPE to listOf("name", "query"),
            TransactionTemplate.TYPE to listOf("payeeName", "categoryName"),
            Holding.TYPE to listOf("name"),
            CryptoHolding.TYPE to listOf("name", "symbol", "coinId"),
            CustomReport.TYPE to listOf("name"),
            RetailOrder.TYPE to listOf("retailer"),
            OrderColumnMapping.TYPE to listOf("retailer"),
        )

    private val budget =
        mapOf(
            "payees" to listOf("name"),
            "categories" to listOf("name"),
            "category_groups" to listOf("name"),
            "accounts" to listOf("name"),
            "schedules" to listOf("name"),
            "tags" to listOf("tag", "description"),
            "transactions" to listOf("notes", "imported_description"),
            "notes" to listOf("note"),
        )

    private fun secret(
        dataset: String,
        column: String,
    ) = "Secret $dataset $column"

    private fun row(
        dataset: String,
        columns: List<String>,
        before: ((String) -> CrdtValue)? = null,
        after: (String) -> CrdtValue,
    ) = RowChange(dataset, "row", columns.map { FieldChange(it, before?.invoke(it), after(it), "now") })

    /** Every title and detail row the history writes for added and renamed records of each kind. */
    private fun texts(maskNames: Boolean): List<String> {
        val state =
            AppState().apply {
                privacyModeEnabled = maskNames
                privacyMaskNames = maskNames
            }
        val shown = mutableListOf<String>()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val describer = ChangeDescriber(emptyMap(), state)
                val extension = ExtensionChangeDescriber(emptyMap(), state)
                budget.forEach { (dataset, columns) ->
                    val added = row(dataset, columns) { CrdtValue.Text(secret(dataset, it)) }
                    shown += describer.title(ChangeSet("id", 0, "node", listOf(added)))
                    shown += describer.details(added).map { it.second }
                }
                planning.forEach { (dataset, columns) ->
                    val quoted = { column: String -> CrdtValue.Text("\"${secret(dataset, column)}\"") }
                    val added = row(dataset, columns, { CrdtValue.Null }, quoted)
                    shown += extension.title(added)
                    shown += extension.details(added).map { it.second }
                    columns.forEach { column ->
                        shown += extension.title(row(dataset, listOf(column), quoted) { CrdtValue.Text("\"Secret new\"") })
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        return shown
    }

    @Test
    fun hiddenNamesStayHiddenForEveryKindOfRecord() {
        val shown = texts(maskNames = true)

        assertEquals(emptyList(), shown.filter { "Secret" in it })
    }

    @Test
    fun shownNamesAreInTheDetails() {
        val shown = texts(maskNames = false)

        (budget + planning).forEach { (dataset, columns) ->
            columns.forEach { column -> assertTrue(shown.any { secret(dataset, column) in it }, "$dataset $column missing") }
        }
    }

    @Test
    fun aFieldWithoutAValueHasNoRowAndCurrencyCodesStay() {
        var rows = emptyList<Pair<String, String>>()
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                val state =
                    AppState().apply {
                        privacyModeEnabled = true
                        privacyMaskNames = true
                    }
                val values = mapOf("from" to "\"EUR\"", "currency" to "\"\"", "dismissed" to "[]")
                val added = row(ExchangeRate.TYPE, values.keys.toList(), { CrdtValue.Null }) { CrdtValue.Text(values.getValue(it)) }
                rows = ExtensionChangeDescriber(emptyMap(), state).details(added)
            }
        }
        composeTestRule.waitForIdle()

        assertEquals(listOf("EUR"), rows.map { it.second })
    }
}
