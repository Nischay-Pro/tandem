package app.tandemforactual.wear.link

import app.tandemforactual.watch.link.LinkException
import app.tandemforactual.watch.link.LinkFailure
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class PairingFlowTest {
    private suspend fun steps(vararg outcomes: LinkFailure?): List<PairingStep> {
        val seen = mutableListOf<PairingStep>()
        var attempt = 0
        pairUntilDone({ show ->
            val failure = outcomes[attempt++]
            if (failure == LinkFailure.AUTHENTICATION || failure == null) show("7K2MQ9TD")
            if (failure != null) throw LinkException(failure, null)
        }) { seen += it }
        return seen
    }

    @Test
    fun theWatchKeepsLookingUntilThePhoneOpensLinking() =
        runTest {
            val seen = steps(LinkFailure.BUSY, LinkFailure.CLOSED, null)

            assertEquals(
                listOf(PairingStep.Looking, PairingStep.Looking, PairingStep.Looking, PairingStep.Showing("7K2MQ9TD"), PairingStep.Linked),
                seen,
            )
        }

    @Test
    fun aWrongCodeIsAFailureThePersonSees() =
        runTest {
            val seen = steps(LinkFailure.AUTHENTICATION)

            assertEquals(PairingStep.Failed(PairingProblem.WRONG_CODE), seen.last())
        }

    @Test
    fun withoutAPhoneToTryTheWatchStopsLookingAndSaysWhy() =
        runTest {
            listOf(PairingProblem.BLUETOOTH_OFF, PairingProblem.NO_PHONE).forEach { problem ->
                val seen = mutableListOf<PairingStep>()

                pairUntilDone({ throw NoPhoneException(problem) }) { seen += it }

                assertEquals(listOf(PairingStep.Looking, PairingStep.Failed(problem)), seen)
            }
        }

    @Test
    fun eachFailureSaysWhatToDo() {
        assertEquals(PairingProblem.UPDATE_PHONE, pairingProblem(LinkFailure.UPDATE_PHONE, shown = false))
        assertEquals(PairingProblem.UPDATE_WATCH, pairingProblem(LinkFailure.UPDATE_WATCH, shown = false))
        assertEquals(PairingProblem.DECLINED, pairingProblem(LinkFailure.REJECTED, shown = true))
        assertEquals(PairingProblem.TIMED_OUT, pairingProblem(LinkFailure.TIMEOUT, shown = true))
        assertEquals(null, pairingProblem(LinkFailure.TIMEOUT, shown = false))
        assertEquals(PairingProblem.LOST, pairingProblem(LinkFailure.CLOSED, shown = true))
        assertEquals(PairingProblem.LOST, pairingProblem(LinkFailure.MALFORMED, shown = false))
    }
}
