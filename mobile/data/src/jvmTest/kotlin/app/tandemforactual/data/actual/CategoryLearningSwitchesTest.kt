package app.tandemforactual.data.actual

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CategoryLearningSwitchesTest {
    private val fixture = editsFixture()
    private val switches = CategoryLearningSwitches(fixture.writer)
    private val bakery = fixture.edits.createPayee("Corner Bakery")

    @Test
    fun learningIsOnUntilTheBudgetTurnsItOff() {
        assertTrue(switches.enabled())

        fixture.edits.setLearnCategories(false)
        assertFalse(switches.enabled())

        fixture.edits.setLearnCategories(true)
        assertTrue(switches.enabled())
    }

    @Test
    fun aPayeeLearnsUntilItIsTurnedOff() {
        assertTrue(switches.payeeLearns(bakery))

        fixture.edits.setPayeeLearnsCategories(bakery, false)
        assertFalse(switches.payeeLearns(bakery))

        fixture.edits.setPayeeLearnsCategories(bakery, true)
        assertTrue(switches.payeeLearns(bakery))
    }

    @Test
    fun aPayeeThatIsGoneDoesNotLearn() {
        assertFalse(switches.payeeLearns("missing-payee"))
        fixture.rejects("Choose a payee in this budget") { setPayeeLearnsCategories("missing-payee", true) }
    }
}
