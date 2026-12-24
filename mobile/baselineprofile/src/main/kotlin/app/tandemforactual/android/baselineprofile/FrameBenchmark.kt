package app.tandemforactual.android.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FrameBenchmark {
    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Before
    fun signIn() = Tandem.device().signInIfNeeded()

    @Test
    fun budgetScroll() =
        frames(Tandem.BUDGET) {
            repeat(SCROLLS) { device.scrollContent(down = true) }
            repeat(SCROLLS) { device.scrollContent(down = false) }
        }

    @Test
    fun activityScroll() =
        frames(Tandem.ACTIVITY) {
            repeat(SCROLLS) { device.scrollContent(down = true) }
            repeat(SCROLLS) { device.scrollContent(down = false) }
        }

    @Test
    fun tabSwitches() =
        frames(Tandem.HOME) {
            listOf(Tandem.ACTIVITY, Tandem.BUDGET, Tandem.SETTINGS, Tandem.HOME).forEach { device.selectTab(it) }
        }

    @Test
    fun editorOpenAndClose() =
        frames(Tandem.ACTIVITY) {
            device.openNewTransaction()
            device.backToShell()
        }

    private fun frames(
        startTab: String,
        measure: MacrobenchmarkScope.() -> Unit,
    ) = benchmarkRule.measureRepeated(
        packageName = Tandem.packageName,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = CompilationMode.Partial(BaselineProfileMode.Require),
        startupMode = StartupMode.WARM,
        iterations = ITERATIONS,
        setupBlock = {
            pressHome()
            startActivityAndWatch()
            device.waitForShell()
            device.selectTab(startTab)
        },
        measureBlock = measure,
    )

    private companion object {
        const val ITERATIONS = 5
    }
}

private const val SCROLLS = 3
