package app.tandemforactual.ui.feature.tags

import kotlin.test.Test
import kotlin.test.assertEquals

class SwatchGapTest {
    @Test
    fun swatchesSpreadSoTheRowReachesBothEdges() {
        assertEquals(10, swatchGapPx(widthPx = 340, swatchPx = 48, minGapPx = 4))
        assertEquals(4, swatchGapPx(widthPx = 4 * 48 + 3 * 4, swatchPx = 48, minGapPx = 4))
    }

    @Test
    fun aRowWithRoomForOneSwatchKeepsTheSmallestGap() {
        assertEquals(4, swatchGapPx(widthPx = 60, swatchPx = 48, minGapPx = 4))
        assertEquals(4, swatchGapPx(widthPx = 30, swatchPx = 48, minGapPx = 4))
    }
}
