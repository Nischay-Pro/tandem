package app.tandemforactual.ui.core.state

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaverScope
import app.tandemforactual.api.client.BankCredentialSource
import app.tandemforactual.data.planning.AccountKind
import app.tandemforactual.data.planning.Compounding
import app.tandemforactual.data.planning.DebtKind
import app.tandemforactual.ui.core.ui.DebtTermsForm
import app.tandemforactual.ui.core.ui.DebtTermsFormSaver
import app.tandemforactual.ui.core.ui.PlanningEditors
import app.tandemforactual.ui.core.ui.restore
import app.tandemforactual.ui.core.ui.snapshot
import app.tandemforactual.ui.feature.accounts.DepositDraft
import app.tandemforactual.ui.feature.accounts.DepositDraftSaver
import app.tandemforactual.ui.feature.banking.RestoredBankStep
import app.tandemforactual.ui.feature.budget.GoalTemplateDraft
import app.tandemforactual.ui.feature.budget.GoalTemplateDraftSaver
import app.tandemforactual.ui.feature.budget.GoalTemplateKind
import app.tandemforactual.ui.feature.budget.grid.BulkFill
import app.tandemforactual.ui.feature.budget.grid.BulkFillSaver
import app.tandemforactual.ui.feature.rules.RuleActionDraft
import app.tandemforactual.ui.feature.rules.RuleActionKind
import app.tandemforactual.ui.feature.rules.RuleConditionDraft
import app.tandemforactual.ui.feature.rules.RuleConditionField
import app.tandemforactual.ui.feature.rules.RuleDraft
import app.tandemforactual.ui.feature.rules.RuleEdit
import app.tandemforactual.ui.feature.rules.RuleEditSaver
import app.tandemforactual.ui.feature.rules.RuleStage
import app.tandemforactual.ui.feature.schedules.components.ScheduleDraftProblem
import app.tandemforactual.ui.feature.schedules.components.ScheduleDraftValues
import app.tandemforactual.ui.feature.schedules.components.ScheduleEditDraft
import kotlin.test.Test
import kotlin.test.assertEquals

/** Every entry of every enum a form saves has to come back, not only the first one a test would pick. */
class SavedFormEnumsTest {
    private val everything = SaverScope { true }

    @Test
    fun everyDepositCompoundingComesBack() {
        Compounding.entries.forEach { compounding ->
            val draft = DepositDraft("4.25", compounding, "100.00", "2028-01-01")
            assertEquals(draft, DepositDraftSaver.restore(with(DepositDraftSaver) { everything.save(draft) }!!), compounding.name)
        }
    }

    @Test
    fun everyDebtKindComesBack() {
        DebtKind.entries.forEach { kind ->
            val form = DebtTermsForm("19.9", "25", "12", "3", "5000", kind, paysInFull = false, keepPrivate = true)
            val saved = with(DebtTermsFormSaver) { everything.save(mutableStateOf(form)) }!!
            assertEquals(form, DebtTermsFormSaver.restore(saved)!!.value, kind.name)
        }
    }

    @Test
    fun everyAccountKindComesBackThroughThePlanningEditors() {
        AccountKind.entries.forEach { kind ->
            val account = LiveAccountSummary("account-1", "Everyday Checking", null, kind, offBudget = false)
            val editors = PlanningEditors().apply { debtAccount = account }
            val restored = PlanningEditors().apply { restore(editors.snapshot()!!) }
            assertEquals(kind, restored.debtAccount?.kind, kind.name)
        }
    }

    @Test
    fun everyGoalTemplateKindComesBack() {
        GoalTemplateKind.entries.forEach { kind ->
            val draft = GoalTemplateDraft(kind, amount = "1200")
            val saved = with(GoalTemplateDraftSaver) { everything.save(mutableStateOf(draft)) }!!
            assertEquals(draft, GoalTemplateDraftSaver.restore(saved)!!.value, kind.name)
        }
    }

    @Test
    fun everyBulkFillComesBack() {
        BulkFill.entries.forEach { fill ->
            val saved = with(BulkFillSaver) { everything.save(mutableStateOf(fill)) }!!
            assertEquals(fill, BulkFillSaver.restore(saved)!!.value, fill.name)
        }
    }

    @Test
    fun everyRuleStageConditionFieldAndActionKindComesBack() {
        RuleStage.entries.forEach { stage ->
            assertEquals(stage, restoredRule(RuleDraft(stage = stage)).typed.stage, stage.name)
        }
        RuleConditionField.entries.forEach { field ->
            val draft = RuleDraft(conditions = listOf(RuleConditionDraft(field)))
            val conditions = restoredRule(draft).typed.conditions
            assertEquals(field, conditions.single().field, field.name)
        }
        RuleActionKind.entries.forEach { kind ->
            val draft = RuleDraft(actions = listOf(RuleActionDraft(kind)))
            val actions = restoredRule(draft).typed.actions
            assertEquals(kind, actions.single().kind, kind.name)
        }
    }

    @Test
    fun everyScheduleProblemComesBack() {
        val values = ScheduleDraftValues(name = "Rent", amount = "1200.00")
        ScheduleDraftProblem.entries.forEach { problem ->
            val saved = with(ScheduleEditDraft.Saver) { everything.save(ScheduleEditDraft(values, editError = problem)) }!!
            assertEquals(problem, ScheduleEditDraft.Saver.restore(saved)!!.editError, problem.name)
        }
    }

    @Test
    fun everyBankCredentialSourceComesBack() {
        BankCredentialSource.entries.forEach { source ->
            val restored = RestoredBankStep.decode(listOf("account-1", null, null, true, source.name))
            assertEquals(source, restored!!.simpleFinCurrent, source.name)
        }
    }

    private fun restoredRule(draft: RuleDraft): RuleEdit {
        val saved = with(RuleEditSaver) { everything.save(mutableStateOf<RuleEdit?>(RuleEdit(draft, draft))) }!!
        return RuleEditSaver.restore(saved)!!.value!!
    }
}
