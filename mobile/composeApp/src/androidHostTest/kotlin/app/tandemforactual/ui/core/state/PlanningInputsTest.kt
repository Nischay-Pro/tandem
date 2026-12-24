package app.tandemforactual.ui.core.state

import androidx.compose.runtime.saveable.SaverScope
import app.tandemforactual.data.planning.BackupArchive
import app.tandemforactual.data.planning.GoalSplit
import app.tandemforactual.data.planning.OpenedBackup
import app.tandemforactual.data.planning.PayoffStrategy
import app.tandemforactual.ui.app.shell.useSwitchedServer
import app.tandemforactual.ui.core.session.PlanningBackupSource
import app.tandemforactual.ui.core.session.SampleBudget
import app.tandemforactual.ui.core.session.SwitchedServer
import app.tandemforactual.ui.core.session.planningBackupJson
import kotlin.io.path.createTempFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class PlanningInputsTest {
    private val typed =
        PlanningInputs(
            goalMonthly = "",
            goalSplit = GoalSplit.EVEN,
            goalOrder = listOf("trip", "boat"),
            debtStrategy = PayoffStrategy.SNOWBALL,
            debtExtraMinor = 2_500L,
            whatIfIncomeChangeMinor = -10_000L,
            whatIfSpendingChangeMinor = 5_000L,
            whatIfToDebtPercent = 75L,
            extraMoney = "150",
        )

    @Test
    fun eachBudgetKeepsItsOwnInputs() {
        val state = AppState().apply { selectedBudgetId = "first" }
        state.updatePlanningInputs { copy(goalMonthly = "200") }
        state.updatePlanningInputs { copy(debtExtraMinor = 2_500L) }
        state.selectedBudgetId = "second"
        assertEquals(PlanningInputs(), state.planningInputs)
        state.selectedBudgetId = "first"
        assertEquals(PlanningInputs(goalMonthly = "200", debtExtraMinor = 2_500L), state.planningInputs)

        state.clearBudgetSession()
        assertEquals(emptyMap(), state.planningInputsByBudget)
    }

    @Test
    fun inputsSurviveTheAppBeingRestored() {
        val byBudget = mapOf("first" to typed, "second" to PlanningInputs())
        assertEquals(byBudget, decodePlanningInputs(encodePlanningInputs(byBudget)))
    }

    @Test
    fun theAppStateSaverKeepsEveryBudgetsInputs() {
        val state = AppState().apply { planningInputsByBudget = mapOf("first" to typed, "second" to PlanningInputs(extraMoney = "20")) }
        val saved = with(AppState.Saver) { SaverScope { true }.save(state) }
        assertEquals(state.planningInputsByBudget, AppState.Saver.restore(assertNotNull(saved))?.planningInputsByBudget)
    }

    @Test
    fun unreadableInputsStartOver() {
        assertEquals(emptyMap(), decodePlanningInputs(null))
        assertEquals(emptyMap(), decodePlanningInputs("not json"))
        assertEquals(emptyMap(), decodePlanningInputs("[]"))
        assertEquals(mapOf("first" to PlanningInputs()), decodePlanningInputs("""{"first":{"goalSplit":"NEWER"}}"""))
    }

    private val source = PlanningBackupSource("first", "Home", "2026-12-23")

    private fun backedUp(inputs: PlanningInputs?): OpenedBackup.Contents =
        createTempFile(suffix = ".json").toFile().let { file ->
            file.writeText(planningBackupJson(emptyList(), source, inputs?.toJson()))
            BackupArchive.openFile(file.path, null, file.parent.orEmpty()).also { file.delete() } as OpenedBackup.Contents
        }

    @Test
    fun aBackupHoldsEveryPlanningInputAPersonTypes() {
        val starting = PlanningInputs()
        val fields =
            PlanningInputs::class.java.declaredFields.filterNot {
                it.isSynthetic ||
                    java.lang.reflect.Modifier
                        .isStatic(it.modifiers)
            }
        assertTrue(fields.isNotEmpty())
        fields.forEach { field ->
            field.isAccessible = true
            assertNotEquals(field.get(starting), field.get(typed), "${field.name} must be set in the test's typed inputs")
        }

        val restored = planningInputsFrom(assertNotNull(backedUp(typed).planningInputs))

        assertEquals(typed, restored)
    }

    @Test
    fun aBackupWithoutInputsStillOpensAndLeavesWhatTheBudgetHas() {
        val state = AppState().apply { planningInputsByBudget = mapOf("first" to typed) }
        val older = backedUp(null)

        assertNull(older.planningInputs)
        state.restorePlanningInputs("first", older.planningInputs)
        assertEquals(mapOf("first" to typed), state.planningInputsByBudget)
        state.restorePlanningInputs("second", backedUp(typed).planningInputs)
        assertEquals(typed, state.planningInputsByBudget["second"])
    }

    @Test
    fun theSavedSettingsKeepInputsAcrossRestarts() {
        val state = AppState().apply { planningInputsByBudget = mapOf("first" to typed) }
        val restarted = AppState().apply { restorePersistentSettings(state.persistentSettings()) }

        assertEquals(state.planningInputsByBudget, restarted.planningInputsByBudget)
        assertEquals(typed.toJson(), savedPlanningInputsJson(state.persistentSettings()[PLANNING_INPUTS_KEY], "first"))
        assertNull(savedPlanningInputsJson(state.persistentSettings()[PLANNING_INPUTS_KEY], "other"))
        assertNull(savedPlanningInputsJson(null, "first"))
        assertEquals(emptyMap(), AppState().apply { restorePersistentSettings(emptyMap()) }.planningInputsByBudget)
    }

    @Test
    fun inputsFromABackupAreHeldToASaneRange() {
        val wild =
            buildJsonObject {
                put("whatIfToDebt", 9_000_000_000_000L)
                put("whatIfIncome", Long.MAX_VALUE)
                put("whatIfSpending", Long.MIN_VALUE)
                put("debtExtra", -5L)
            }
        val read = planningInputsFrom(wild)
        assertEquals(100L, read.whatIfToDebtPercent)
        assertEquals(100_000_000_000L, read.whatIfIncomeChangeMinor)
        assertEquals(-100_000_000_000L, read.whatIfSpendingChangeMinor)
        assertEquals(0L, read.debtExtraMinor)
        assertEquals(0L, planningInputsFrom(buildJsonObject { put("whatIfToDebt", -40L) }).whatIfToDebtPercent)
        val wrong =
            planningInputsFrom(
                buildJsonObject {
                    put("whatIfToDebt", "lots")
                    put("whatIfIncome", true)
                },
            )
        assertNull(wrong.whatIfToDebtPercent)
        assertEquals(0L, wrong.whatIfIncomeChangeMinor)
    }

    @Test
    fun removedSamplesLoseTheirInputsAndOtherBudgetsKeepThem() {
        val sample = SampleBudget.ENVELOPE.budgetId
        val state = AppState().apply { planningInputsByBudget = mapOf(sample to typed, "first" to typed) }

        state.dropInputsOfRemovedSamples(onDevice = setOf(sample, "first"))
        assertEquals(setOf(sample, "first"), state.planningInputsByBudget.keys)
        state.dropInputsOfRemovedSamples(onDevice = setOf("first"))
        assertEquals(setOf("first"), state.planningInputsByBudget.keys)
    }

    @Test
    fun switchingServerKeepsTheInputsOfBudgetsThatStay() {
        val state = AppState().apply { planningInputsByBudget = mapOf("first" to typed) }

        useSwitchedServer(state, SwitchedServer("https://other.example", ""))

        assertEquals(mapOf("first" to typed), state.planningInputsByBudget)
    }
}
