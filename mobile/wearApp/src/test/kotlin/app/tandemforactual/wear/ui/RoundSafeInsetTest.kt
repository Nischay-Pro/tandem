package app.tandemforactual.wear.ui

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class RoundSafeInsetTest {
    @Test
    fun theSafeInsetKeepsASquaresCornersOnTheCircle() {
        assertEquals(29.29f, roundSafeInset(200.dp, isRound = true).value, 0.01f)
        assertEquals(0f, roundSafeInset(200.dp, isRound = false).value, 0f)
    }
}
