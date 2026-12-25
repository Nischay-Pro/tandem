package app.tandemforactual.ui.feature.activity

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ActivityAccountNameRuleTest {
    @Test
    fun rowsNameTheirAccountOnlyWhenTheBudgetHasSeveral() {
        assertFalse(showsAccountNames(0))
        assertFalse(showsAccountNames(1))
        assertTrue(showsAccountNames(2))
        assertTrue(showsAccountNames(7))
    }
}
