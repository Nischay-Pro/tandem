package app.tandemforactual.ui.feature.retirement

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpouseDraftTest {
    @Test
    fun aBirthYearOfOneToThreeDigitsOrOutsideTheRangeIsInvalidButAnEmptyOneIsNot() {
        val draft = SpouseDraft(null)

        assertFalse(draft.birthYearInvalid)
        listOf("1", "19", "198", "1860", "2200").forEach { typed ->
            draft.birthYear = typed
            assertTrue(draft.birthYearInvalid, typed)
            assertNull(draft.birthYearOrNull, typed)
        }
        draft.birthYear = "1985"
        assertFalse(draft.birthYearInvalid)
        assertEquals(1985, draft.birthYearOrNull)
    }
}
