package app.tandemforactual.ui.design.templates

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AmountKeypadLayoutTest {
    @Test
    fun theKeypadDropsColumnsSoEveryKeyKeepsItsTouchSize() {
        assertEquals(6, keypadLayoutFor(360.dp).first().size)
        assertEquals(5, keypadLayoutFor(264.dp).first().size)
        assertEquals(4, keypadLayoutFor(220.dp).first().size)
        assertEquals(4, keypadLayoutFor(120.dp).first().size)
    }

    @Test
    fun everyLayoutHasEveryKeyOnceInEvenRows() {
        listOf(360.dp, 264.dp, 220.dp).map(::keypadLayoutFor).forEach { rows ->
            assertTrue(rows.all { it.size == rows.first().size })
            assertEquals(
                18,
                rows
                    .flatten()
                    .filterNotNull()
                    .toSet()
                    .size,
            )
        }
    }
}
