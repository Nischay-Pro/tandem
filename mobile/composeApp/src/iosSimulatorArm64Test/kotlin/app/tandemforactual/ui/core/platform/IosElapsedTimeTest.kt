package app.tandemforactual.ui.core.platform

import kotlin.test.Test
import kotlin.test.assertTrue
import platform.Foundation.NSProcessInfo

class IosElapsedTimeTest {
    @Test
    fun countsMillisecondsAndNeverLessThanTheTimeAwake() {
        val awake = NSProcessInfo.processInfo.systemUptime * 1_000

        val elapsed = elapsedMillisSinceBoot()

        assertTrue(elapsed >= awake.toLong() - 1_000)
        assertTrue(elapsedMillisSinceBoot() - elapsed < 10_000)
    }
}
