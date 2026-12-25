package app.tandemforactual.ui.design.templates

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import app.tandemforactual.ui.WithNumberKeypad
import app.tandemforactual.ui.core.ui.goalProblemField
import app.tandemforactual.ui.design.theme.AccentChoice
import app.tandemforactual.ui.design.theme.TandemTheme
import app.tandemforactual.ui.design.theme.ThemeMode
import app.tandemforactual.ui.feature.accounts.depositProblemField
import app.tandemforactual.ui.feature.accounts.holdingProblemField
import app.tandemforactual.ui.feature.planning.payProblemField
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.accounts_deposit_amount_problem
import app.tandemforactual.ui.generated.resources.accounts_deposit_date_problem
import app.tandemforactual.ui.generated.resources.accounts_deposit_rate_problem
import app.tandemforactual.ui.generated.resources.holding_sheet_cost_problem
import app.tandemforactual.ui.generated.resources.holding_sheet_currency_problem
import app.tandemforactual.ui.generated.resources.holding_sheet_name_problem
import app.tandemforactual.ui.generated.resources.holding_sheet_price_problem
import app.tandemforactual.ui.generated.resources.holding_sheet_units_problem
import app.tandemforactual.ui.generated.resources.paycheck_error_amount
import app.tandemforactual.ui.generated.resources.paycheck_error_date
import app.tandemforactual.ui.generated.resources.paycheck_error_pay_days
import app.tandemforactual.ui.generated.resources.paycheck_error_schedule
import app.tandemforactual.ui.generated.resources.savings_goal_error_date
import app.tandemforactual.ui.generated.resources.savings_goal_error_name
import app.tandemforactual.ui.generated.resources.savings_goal_error_target
import app.tandemforactual.ui.pressNumber
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FieldProblemTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var cost by mutableStateOf<String?>(null)
    private lateinit var problem: FieldProblem

    @Test
    fun aRefusedSaveMarksItsFieldAndClearsWhenThatFieldChanges() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                WithNumberKeypad(null) {
                    problem = rememberFieldProblem()
                    Column {
                        ProblemField(problem, "name") { Text("Name field") }
                        FormNumberField(
                            "cost",
                            "Cost",
                            NumberFieldSpec(NumberKind.WHOLE, fractionDigits = 0),
                            cost,
                            { cost = it },
                            problem = problem,
                        )
                    }
                }
            }
        }

        composeTestRule.runOnIdle { problem.settle(Res.string.holding_sheet_cost_problem, "cost") }
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithText(COST_PROBLEM).assertCountEquals(1)

        composeTestRule.pressNumber("Cost", "5")
        assertEquals("5", cost)
        assertNull(problem.fieldId)
        assertNull(problem.message)
        composeTestRule.onAllNodesWithText(COST_PROBLEM).assertCountEquals(0)
    }

    @Test
    fun aRefusedSaveScrollsToTheFarField() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                Box(Modifier.height(300.dp)) {
                    WithNumberKeypad(null) {
                        problem = rememberFieldProblem()
                        Column {
                            ProblemField(problem, "name") { Text("Name field") }
                            Spacer(Modifier.height(3_000.dp))
                            FormNumberField(
                                "cost",
                                "Cost",
                                NumberFieldSpec(NumberKind.WHOLE, fractionDigits = 0),
                                cost,
                                { cost = it },
                                problem = problem,
                            )
                        }
                    }
                }
            }
        }

        composeTestRule.runOnIdle { problem.settle(Res.string.holding_sheet_cost_problem, "cost") }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(COST_PROBLEM).assertIsDisplayed()
    }

    @Test
    fun aProblemOnAnotherFieldShowsUnderThatFieldOnly() {
        composeTestRule.setContent {
            TandemTheme(ThemeMode.DARK, AccentChoice.ACTUAL_PURPLE, reduceMotion = true) {
                WithNumberKeypad(null) {
                    problem = rememberFieldProblem()
                    Column {
                        ProblemField(problem, "name") { Text("Name field") }
                        FormNumberField(
                            "cost",
                            "Cost",
                            NumberFieldSpec(NumberKind.WHOLE, fractionDigits = 0),
                            cost,
                            { cost = it },
                            problem = problem,
                        )
                    }
                }
            }
        }

        composeTestRule.runOnIdle { problem.settle(Res.string.holding_sheet_name_problem, "name") }
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithText(NAME_PROBLEM).assertCountEquals(1)
        composeTestRule.onAllNodesWithText(COST_PROBLEM).assertCountEquals(0)

        composeTestRule.pressNumber("Cost", "5")
        composeTestRule.onAllNodesWithText(NAME_PROBLEM).assertCountEquals(1)
        assertEquals("name", problem.fieldId)
    }

    @Test
    fun everyRefusalPointsAtItsOwnField() {
        assertEquals("deposit.rate", depositProblemField(Res.string.accounts_deposit_rate_problem))
        assertEquals("deposit.contribution", depositProblemField(Res.string.accounts_deposit_amount_problem))
        assertEquals("deposit.matures", depositProblemField(Res.string.accounts_deposit_date_problem))
        assertEquals("holding.units", holdingProblemField(Res.string.holding_sheet_units_problem))
        assertEquals("holding.cost", holdingProblemField(Res.string.holding_sheet_cost_problem))
        assertEquals("holding.price", holdingProblemField(Res.string.holding_sheet_price_problem))
        assertEquals("holding.currency", holdingProblemField(Res.string.holding_sheet_currency_problem))
        assertEquals("holding.name", holdingProblemField(Res.string.holding_sheet_name_problem))
        assertEquals("pay.date", payProblemField(Res.string.paycheck_error_date))
        assertEquals("pay.schedule", payProblemField(Res.string.paycheck_error_schedule))
        assertEquals("pay.days", payProblemField(Res.string.paycheck_error_pay_days))
        assertEquals("pay.takehome", payProblemField(Res.string.paycheck_error_amount))
        assertEquals("goal.name", goalProblemField(Res.string.savings_goal_error_name))
        assertEquals("goal.target", goalProblemField(Res.string.savings_goal_error_target))
        assertEquals("goal.date", goalProblemField(Res.string.savings_goal_error_date))
    }

    private companion object {
        const val COST_PROBLEM = "Enter what you paid in total, such as 1250."
        const val NAME_PROBLEM = "Enter a ticker or name."
    }
}
