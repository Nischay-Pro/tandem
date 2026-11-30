package app.tandemforactual.ui.core.platform

import app.tandemforactual.ui.core.state.AppState
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShakeDetectorTest {
    private fun detector() = ShakeDetector(thresholdG = 2.5, peaks = 3, windowMillis = 800, cooldownMillis = 1_500)

    @Test
    fun threeQuickJoltsMakeAShake() {
        val shake = detector()
        assertFalse(shake.onReading(3.0, 0.0, 0.0, 0))
        assertFalse(shake.onReading(0.0, -3.0, 0.0, 200))
        assertTrue(shake.onReading(0.0, 0.0, 3.0, 400))
    }

    @Test
    fun gentleMovementAndSlowJoltsAreIgnored() {
        val shake = detector()
        assertFalse(shake.onReading(0.0, 0.0, 1.0, 0))
        assertFalse(shake.onReading(1.5, 1.0, 1.0, 100))
        assertFalse(shake.onReading(3.0, 0.0, 0.0, 200))
        assertFalse(shake.onReading(3.0, 0.0, 0.0, 1_200))
        assertFalse(shake.onReading(3.0, 0.0, 0.0, 2_200))
    }

    @Test
    fun readingsTooCloseTogetherCountAsOneJolt() {
        val shake = detector()
        assertFalse(shake.onReading(3.0, 0.0, 0.0, 0))
        assertFalse(shake.onReading(3.0, 0.0, 0.0, 20))
        assertFalse(shake.onReading(3.0, 0.0, 0.0, 40))
        assertFalse(shake.onReading(3.0, 0.0, 0.0, 120))
        assertTrue(shake.onReading(3.0, 0.0, 0.0, 220))
    }

    @Test
    fun oneShakeTogglesOnceUntilTheCooldownEnds() {
        val shake = detector()
        listOf(0L, 100L).forEach { assertFalse(shake.onReading(3.0, 0.0, 0.0, it)) }
        assertTrue(shake.onReading(3.0, 0.0, 0.0, 200))
        listOf(300L, 400L, 500L).forEach { assertFalse(shake.onReading(3.0, 0.0, 0.0, it)) }
        listOf(1_800L, 1_900L).forEach { assertFalse(shake.onReading(3.0, 0.0, 0.0, it)) }
        assertTrue(shake.onReading(3.0, 0.0, 0.0, 2_000))
    }

    @Test
    fun shakeIsOffByDefaultAndProductionTuningDetectsAShake() {
        assertFalse(AppState().hideAmountsShake)
        val shake = shakeDetector()
        assertFalse(shake.onReading(3.0, 0.0, 0.0, 0))
        assertFalse(shake.onReading(3.0, 0.0, 0.0, 150))
        assertTrue(shake.onReading(3.0, 0.0, 0.0, 300))
    }
}
