package app.tandemforactual.ui.design.money

import androidx.compose.foundation.layout.Column
import androidx.compose.material.Text
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import app.tandemforactual.ui.design.cards.StatTile
import app.tandemforactual.ui.design.inputs.FilterPills
import app.tandemforactual.ui.design.rows.ListRow
import app.tandemforactual.ui.design.rows.ListRowOptions
import app.tandemforactual.ui.design.rows.RowLeading
import app.tandemforactual.ui.design.templates.AmountHero
import app.tandemforactual.ui.design.templates.SettingRow
import app.tandemforactual.ui.design.templates.TransactionAmountField
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TABULAR_NUMERALS
import app.tandemforactual.ui.design.theme.TABULAR_NUMERALS_STYLE
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Wallet
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TabularNumeralsTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun featureSettingsOf(text: String): String? {
        val node = composeTestRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().first()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config
            .getOrNull(SemanticsActions.GetTextLayoutResult)
            ?.action
            ?.invoke(layouts)
        return layouts
            .single()
            .layoutInput.style.fontFeatureSettings
    }

    @Test
    fun oneLineAmountUsesTabularFigures() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                PrivacyAmountText(text = "$1,111.11", privacyModeEnabled = false)
            }
        }

        assertEquals(TABULAR_NUMERALS, featureSettingsOf("$1,111.11"))
    }

    @Test
    fun wrappingAmountUsesTabularFigures() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                PrivacyAmountText(text = "$2,222.22", privacyModeEnabled = false, maxLines = 2)
            }
        }

        assertEquals(TABULAR_NUMERALS, featureSettingsOf("$2,222.22"))
    }

    @Test
    fun theAmountEntryFieldUsesTabularFigures() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                TransactionAmountField(amount = "3,333.33", amountMinorUnits = 333_333L, transactionType = "expense", onShowKeypad = {})
            }
        }

        assertEquals(TABULAR_NUMERALS, featureSettingsOf("3,333.33"))
    }

    @Test
    fun anAmountHerosSupportingLineUsesTabularFigures() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                AmountHero("Balance", "$4,444.44", "Up $5.55 this month")
            }
        }

        assertEquals(TABULAR_NUMERALS, featureSettingsOf("Up $5.55 this month"))
    }

    @Test
    fun aSettingRowsMoneyValueUsesTabularFigures() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    SettingRow("Monthly limit", value = "$6,666.66", icon = Lucide.Wallet, onClick = {})
                    ListRow(
                        "Balance",
                        trailing = "$7,777.77",
                        leading = RowLeading.None,
                        options = ListRowOptions(animateChanges = true),
                    )
                }
            }
        }

        assertEquals(TABULAR_NUMERALS, featureSettingsOf("$6,666.66"))
        assertEquals(TABULAR_NUMERALS, featureSettingsOf("$7,777.77"))
    }

    @Test
    fun rowsTilesAndPillsMarkedAsAmountsUseTabularFigures() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    ListRow("$8,888.88", leading = RowLeading.None, options = ListRowOptions(titleIsAmount = true))
                    ListRow("Savings", "$9,999.99", leading = RowLeading.None, options = ListRowOptions(subtitleIsAmount = true))
                    FilterPills(listOf(1 to "$1,000"), 1, {}, amountLabels = true)
                    StatTile("Money in", "$2,020.20", "3 deposits", amount = true)
                    StatTile("Paid off in", "14 months", "Smallest first")
                }
            }
        }

        listOf("$8,888.88", "$9,999.99", "$1,000", "$2,020.20").forEach { assertEquals(TABULAR_NUMERALS, featureSettingsOf(it), it) }
        assertEquals(null, featureSettingsOf("14 months"))
    }

    @Test
    fun ordinaryTextKeepsProportionalFigures() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Text("12 March 2026")
            }
        }

        assertEquals(null, featureSettingsOf("12 March 2026"))
    }

    @Test
    fun tabularStyleAsksForTheTnumFeature() {
        assertEquals("tnum", TABULAR_NUMERALS_STYLE.fontFeatureSettings)
    }
}
