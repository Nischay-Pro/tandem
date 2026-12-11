package app.tandemforactual.ui

import app.tandemforactual.data.planning.UkReliefSetting
import app.tandemforactual.ui.feature.retirement.UkReliefDraft
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UkReliefDraftTest {
    @Test
    fun changingTheTimingWhilePayeesFailToLoadKeepsTheRelief() {
        val guessed = UkReliefDraft { null }
        guessed.straightAway = true
        assertEquals(UkReliefSetting(straightAway = true), guessed.settings())
        val saved = UkReliefSetting(setOf("hl"), setOf("aviva"))
        val picked = UkReliefDraft { saved }
        picked.straightAway = true
        assertEquals(UkReliefSetting(setOf("hl"), setOf("aviva"), true), picked.settings())
        assertNull(UkReliefDraft { saved }.settings())
    }

    @Test
    fun aSyncWhileTheScreenIsOpenIsShownAndKept() {
        var latest: UkReliefSetting? = null
        val draft = UkReliefDraft { latest }
        assertEquals(setOf("hmrc"), draft.shownRelief(setOf("hmrc")))
        latest = UkReliefSetting(setOf("hl"), setOf("aviva"))
        assertEquals(setOf("hl"), draft.shownRelief(setOf("hmrc")))
        assertEquals(setOf("aviva"), draft.shownTransfers())
        assertFalse(draft.shownStraightAway())
        draft.straightAway = true
        latest = UkReliefSetting(setOf("hl"), setOf("aviva", "lg"))
        assertEquals(UkReliefSetting(setOf("hl"), setOf("aviva", "lg"), true), draft.settings())
    }

    @Test
    fun aPayeeIsEitherReliefOrATransfer() {
        val draft = UkReliefDraft { UkReliefSetting(transfers = setOf("aviva")) }
        val guess = setOf("hmrc")
        assertEquals(setOf("aviva"), draft.picked())
        draft.pickRelief("aviva", guess)
        assertTrue(draft.moved)
        assertEquals(setOf("hmrc", "aviva"), draft.shownRelief(guess))
        assertEquals(emptySet(), draft.shownTransfers())
        draft.pickTransfer("hmrc", guess)
        assertEquals(setOf("aviva"), draft.shownRelief(guess))
        assertEquals(setOf("hmrc"), draft.shownTransfers())
        draft.pickTransfer("hmrc", guess)
        draft.pickRelief("aviva", guess)
        assertEquals(UkReliefSetting(emptySet(), emptySet()), draft.settings())
    }
}
