package app.tandemforactual.android.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StartupBenchmark {
    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Before
    fun signIn() = Tandem.device().signInIfNeeded()

    @Test
    fun coldStartWithoutProfile() = startup(StartupMode.COLD, CompilationMode.None())

    @Test
    fun coldStartWithProfile() = startup(StartupMode.COLD, CompilationMode.Partial(BaselineProfileMode.Require))

    @Test
    fun warmStartWithoutProfile() = startup(StartupMode.WARM, CompilationMode.None())

    @Test
    fun warmStartWithProfile() = startup(StartupMode.WARM, CompilationMode.Partial(BaselineProfileMode.Require))

    private fun startup(
        mode: StartupMode,
        compilation: CompilationMode,
    ) = benchmarkRule.measureRepeated(
        packageName = Tandem.packageName,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = compilation,
        startupMode = mode,
        iterations = ITERATIONS,
        setupBlock = { pressHome() },
    ) {
        startActivityAndWatch()
        device.waitForShell()
    }

    private companion object {
        const val ITERATIONS = 10
    }
}
