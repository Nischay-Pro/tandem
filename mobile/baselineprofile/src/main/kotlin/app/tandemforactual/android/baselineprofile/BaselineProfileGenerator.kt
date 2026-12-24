package app.tandemforactual.android.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val baselineProfileRule = BaselineProfileRule()

    @Before
    fun signIn() = Tandem.device().signInIfNeeded()

    @Test
    fun coldStart() = collect(startup = true) {}

    @Test
    fun budget() = collect { device.scrollBudget() }

    @Test
    fun activity() = collect { device.scrollActivityAndSearch() }

    @Test
    fun addTransaction() = collect { device.addTransactionAndCancel() }

    @Test
    fun accountsReportsAndSettings() =
        collect {
            device.openAccountRegister()
            device.openReportDetail()
            device.browseSettings()
        }

    private fun collect(
        startup: Boolean = false,
        journey: MacrobenchmarkScope.() -> Unit,
    ) = baselineProfileRule.collect(
        packageName = Tandem.packageName,
        maxIterations = MAX_ITERATIONS,
        includeInStartupProfile = startup,
    ) {
        pressHome()
        startActivityAndWatch()
        device.waitForShell()
        journey()
    }

    private companion object {
        const val MAX_ITERATIONS = 3
    }
}
