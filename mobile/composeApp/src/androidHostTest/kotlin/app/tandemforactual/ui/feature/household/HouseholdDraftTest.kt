package app.tandemforactual.ui.feature.household

import app.tandemforactual.data.planning.Household
import app.tandemforactual.data.planning.HouseholdPerson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HouseholdDraftTest {
    @Test
    fun startsWithTwoPeopleAndTakesNamesFromActual() {
        val draft = HouseholdDraft.from(null)
        assertEquals(listOf("p1", "p2"), draft.people.map { it.id })
        assertTrue(draft.valid)
        draft.suggestNames(listOf("Sam", "Alex", "Jo"))
        assertEquals(listOf("Sam", "Alex", "Jo"), draft.people.map { it.name })
        assertEquals("p3", draft.people.last().id)
        draft.suggestNames(listOf("Other"))
        assertEquals("Sam", draft.people.first().name)
    }

    @Test
    fun sharesAreBlankForAnEvenSplitOrAddUpToAHundred() {
        val draft = HouseholdDraft.from(null)
        draft.people[0].share = "60"
        assertFalse(draft.sharesValid)
        assertFalse(draft.valid)
        draft.people[1].share = "40"
        assertTrue(draft.valid)
        assertEquals(listOf(60, 40), draft.build().people.map { it.sharePercent })
    }

    @Test
    fun removingSomeoneMakesTheirAccountsJoint() {
        val saved =
            Household(
                listOf(HouseholdPerson("p1", "Sam", 0), HouseholdPerson("p2", "Alex", 0), HouseholdPerson("p3", "Jo", 100)),
                mapOf("card" to "p3", "checking" to "p1"),
                setOf("groceries"),
            )
        val draft = HouseholdDraft.from(saved)
        assertEquals(saved, draft.build())
        assertEquals(listOf("", "", "100"), draft.people.map { it.share })
        draft.remove(draft.people.last())
        assertEquals(mapOf("checking" to "p1"), draft.build().accountOwners)
        draft.setOwner("card", "p2")
        draft.setOwner("checking", "")
        assertEquals(mapOf("card" to "p2"), draft.build().accountOwners)
        draft.add()
        assertEquals("p3", draft.people.last().id)
        draft.people.forEach { it.share = "" }
        assertEquals(setOf("groceries"), draft.build().sharedCategoryIds)
        assertTrue(draft.valid)
    }
}
