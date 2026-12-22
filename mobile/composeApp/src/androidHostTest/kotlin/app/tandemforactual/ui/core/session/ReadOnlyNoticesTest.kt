package app.tandemforactual.ui.core.session

import app.tandemforactual.api.client.TandemApiClient
import app.tandemforactual.data.store.BudgetReadOnlyException
import app.tandemforactual.data.store.ReadOnlyNoticeCounts
import app.tandemforactual.data.store.ReadOnlyReason
import app.tandemforactual.ui.core.automation.AutomationErrorCode
import app.tandemforactual.ui.core.automation.AutomationException
import app.tandemforactual.ui.core.automation.readOnlyAutomationError
import app.tandemforactual.ui.core.automation.requireAutomationWritable
import app.tandemforactual.ui.core.format.pluralUiText
import app.tandemforactual.ui.core.format.uiText
import app.tandemforactual.ui.core.session.transactions.undoNoticeActionLabel
import app.tandemforactual.ui.core.state.AppRoute
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.read_only_alert_held
import app.tandemforactual.ui.generated.resources.read_only_alert_open
import app.tandemforactual.ui.generated.resources.read_only_alert_refused
import app.tandemforactual.ui.generated.resources.read_only_change_not_saved
import app.tandemforactual.ui.generated.resources.read_only_confirm_automation_apps
import app.tandemforactual.ui.generated.resources.read_only_confirm_automations
import app.tandemforactual.ui.generated.resources.read_only_confirm_background
import app.tandemforactual.ui.generated.resources.read_only_confirm_bank_history
import app.tandemforactual.ui.generated.resources.read_only_confirm_pending
import app.tandemforactual.ui.generated.resources.read_only_confirm_schedules
import app.tandemforactual.ui.generated.resources.read_only_turn_off
import app.tandemforactual.ui.generated.resources.session_read_only_actual
import app.tandemforactual.ui.generated.resources.session_read_only_sample
import app.tandemforactual.ui.generated.resources.session_storage_full
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReadOnlyNoticesTest {
    @Test
    fun eachKindOfReadOnlySaysWhyAChangeWasNotSaved() {
        assertEquals(uiText(Res.string.read_only_change_not_saved), readOnlyRefusalText(ReadOnlyReason.LOCKED))
        assertEquals(uiText(Res.string.session_read_only_sample), readOnlyRefusalText(ReadOnlyReason.SAMPLE_BUDGET))
        assertEquals(uiText(Res.string.session_read_only_actual), readOnlyRefusalText(ReadOnlyReason.ACTUAL_UNSUPPORTED))
        val fallback = uiText(Res.string.session_storage_full)
        assertEquals(
            uiText(Res.string.read_only_change_not_saved),
            localStorageFailureMessage(IllegalStateException("save failed", BudgetReadOnlyException(ReadOnlyReason.LOCKED)), fallback),
        )
    }

    @Test
    fun onlyLockEditingOffersToTurnItOff() {
        val locked = readOnlyNotice(1, ReadOnlyReason.LOCKED)
        assertEquals(AppRoute.SECURITY_PRIVACY, locked.openRoute)
        assertEquals(uiText(Res.string.read_only_turn_off), undoNoticeActionLabel(locked))
        val sample = readOnlyNotice(2, ReadOnlyReason.SAMPLE_BUDGET)
        assertNull(sample.openRoute)
        assertNull(undoNoticeActionLabel(sample))
    }

    @Test
    fun aRefusedChangeShowsTheNoticeAndPlanningRecordsAreNotSaved(): Unit =
        runBlocking {
            val session = TandemMobileSession(TandemApiClient(), null, { 0L })
            assertNull(session.writeLock.reason())
            session.setReadOnlyMode(enabled = true)
            assertEquals(ReadOnlyReason.LOCKED, session.writeLock.reason())
            assertFalse(session.planning.deletePaySchedule("budget-1"))
            assertEquals(uiText(Res.string.read_only_change_not_saved), session.transactions.undoNotice?.message)
            session.transactions.dismissUndoNotice(session.transactions.undoNotice!!.id)
            session.refuseWriteInReadOnlyMode()
            assertEquals(AppRoute.SECURITY_PRIVACY, session.transactions.undoNotice?.openRoute)
            session.setReadOnlyMode(enabled = false, sample = true)
            assertEquals(ReadOnlyReason.SAMPLE_BUDGET, session.writeLock.reason())
            session.setReadOnlyMode(enabled = false, actualUnsupported = true)
            assertEquals(ReadOnlyReason.ACTUAL_UNSUPPORTED, session.writeLock.reason())
            session.setReadOnlyMode(enabled = false)
            assertNull(session.writeLock.reason())
        }

    @Test
    fun theConfirmationListsWhatReadOnlyHoldsBack() {
        val always =
            listOf(
                uiText(Res.string.read_only_confirm_schedules),
                uiText(Res.string.read_only_confirm_background),
                uiText(Res.string.read_only_confirm_automation_apps),
            )
        assertEquals(always, readOnlyConfirmationLines(pendingWrites = 0, hasBankLinks = false))
        assertEquals(
            listOf(pluralUiText(Res.plurals.read_only_confirm_pending, 3, 3)) + always + uiText(Res.string.read_only_confirm_bank_history),
            readOnlyConfirmationLines(pendingWrites = 3, hasBankLinks = true),
        )
    }

    @Test
    fun theConfirmationNamesSiriOnlyWhereItExists() {
        val android = readOnlyConfirmationLines(pendingWrites = 0, hasBankLinks = false, viaShortcuts = false)
        val ios = readOnlyConfirmationLines(pendingWrites = 0, hasBankLinks = false, viaShortcuts = true)
        assertEquals(uiText(Res.string.read_only_confirm_automation_apps), android.last())
        assertEquals(uiText(Res.string.read_only_confirm_automations), ios.last())
        runBlocking {
            assertFalse("Siri" in getString(Res.string.read_only_confirm_automation_apps))
            assertTrue("Siri" in getString(Res.string.read_only_confirm_automations))
        }
    }

    @Test
    fun theNotificationCountsRefusedAndWaitingChanges() {
        assertEquals(listOf(uiText(Res.string.read_only_alert_open)), readOnlyAlertMessage(ReadOnlyNoticeCounts(0, 0)))
        assertEquals(
            listOf(
                pluralUiText(Res.plurals.read_only_alert_refused, 2, 2),
                pluralUiText(Res.plurals.read_only_alert_held, 1, 1),
                uiText(Res.string.read_only_alert_open),
            ),
            readOnlyAlertMessage(ReadOnlyNoticeCounts(2, 1)),
        )
    }

    @Test
    fun automationsGetTheirUsualRefusal(): Unit =
        runBlocking {
            assertEquals(AutomationErrorCode.READ_ONLY, readOnlyAutomationError(ReadOnlyReason.LOCKED).code)
            assertEquals(AutomationErrorCode.READ_ONLY, readOnlyAutomationError(ReadOnlyReason.ACTUAL_UNSUPPORTED).code)
            assertEquals(AutomationErrorCode.NO_BUDGET, readOnlyAutomationError(ReadOnlyReason.SAMPLE_BUDGET).code)
            val refused =
                assertFailsWith<AutomationException> {
                    SessionWriteLock(null).apply { current = ReadOnlyReason.LOCKED }.requireAutomationWritable("budget-1")
                }
            assertEquals(AutomationErrorCode.READ_ONLY, refused.code)
            SessionWriteLock(null).requireAutomationWritable("budget-1")
        }
}
