package app.tandemforactual.ui.feature.reports

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.core.TABULAR_NUMERALS
import app.tandemforactual.ui.design.charts.areaChartValueLabelStyle
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ChartAxisFiguresTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun textLayouts(): List<TextLayoutResult> =
        composeTestRule
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .map { node ->
                val layouts = mutableListOf<TextLayoutResult>()
                node.config
                    .getOrNull(SemanticsActions.GetTextLayoutResult)
                    ?.action
                    ?.invoke(layouts)
                layouts.single()
            }

    private fun featureSettingsByText(): Map<String, String?> =
        textLayouts().associate { it.layoutInput.text.text to it.layoutInput.style.fontFeatureSettings }

    @Test
    fun amountAxisLabelsUseTabularFiguresAndMonthLabelsDoNot() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Column {
                    ReportYAxis(listOf("$2.5K", "$1.2K", "$0"), Modifier.height(120.dp))
                    ReportMonthAxis(listOf("2026-10", "2026-11"), 200.dp, 100.dp, "2026-11")
                }
            }
        }

        val settings = featureSettingsByText()
        listOf("$2.5K", "$1.2K", "$0").forEach { assertEquals(TABULAR_NUMERALS, settings[it], it) }
        val months = settings.filterKeys { it !in setOf("$2.5K", "$1.2K", "$0") }
        assertEquals(2, months.size)
        months.forEach { (label, features) -> assertEquals(null, features, label) }
    }

    @Test
    fun onlyThePeriodHoldingTodayIsBold() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                ReportMonthAxis(listOf("2026-10", "2026-11", "2026-12"), 300.dp, 100.dp, "2026-11")
            }
        }

        val weights = textLayouts().map { it.layoutInput.style.fontWeight }
        assertEquals(listOf(FontWeight.Normal, FontWeight.Bold, FontWeight.Normal), weights)
    }

    @Test
    fun areaChartAmountLabelsUseTabularFigures() {
        var style: TextStyle? = null
        composeTestRule.setContent {
            TandemTheme(ThemeMode.LIGHT, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                style = areaChartValueLabelStyle(Color.Gray)
            }
        }
        composeTestRule.waitForIdle()

        assertEquals(TABULAR_NUMERALS, style?.fontFeatureSettings)
        assertEquals(Color.Gray, style?.color)
    }
}
