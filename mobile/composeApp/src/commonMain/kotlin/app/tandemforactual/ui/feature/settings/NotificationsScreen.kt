@file:Suppress("ktlint:standard:function-naming")

package app.tandemforactual.ui.feature.settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.tandemforactual.data.store.QuietHours
import app.tandemforactual.ui.core.DAYS_PER_WEEK
import app.tandemforactual.ui.core.format.formatCurrency
import app.tandemforactual.ui.core.platform.appIconBadgeSupported
import app.tandemforactual.ui.core.platform.timeSensitiveAlertsSupported
import app.tandemforactual.ui.core.state.AppState
import app.tandemforactual.ui.core.state.formatCurrency
import app.tandemforactual.ui.core.ui.BackgroundAlertsNotice
import app.tandemforactual.ui.design.buttons.TandemActionButton
import app.tandemforactual.ui.design.buttons.TandemActionButtonTone
import app.tandemforactual.ui.design.cards.SurfaceCard
import app.tandemforactual.ui.design.feedback.AnimatedReveal
import app.tandemforactual.ui.design.inputs.WrappingFilterPills
import app.tandemforactual.ui.design.rows.DividerLine
import app.tandemforactual.ui.design.rows.SectionCard
import app.tandemforactual.ui.design.templates.InfoBubble
import app.tandemforactual.ui.design.templates.PageColumn
import app.tandemforactual.ui.design.templates.ToggleRow
import app.tandemforactual.ui.design.theme.TandemMotion
import app.tandemforactual.ui.design.theme.TandemSpacing
import app.tandemforactual.ui.design.theme.TandemTypography
import app.tandemforactual.ui.design.theme.tandemMotionSpec
import app.tandemforactual.ui.design.theme.tandemPalette
import app.tandemforactual.ui.design.theme.tandemReduceMotion
import app.tandemforactual.ui.generated.resources.Res
import app.tandemforactual.ui.generated.resources.nav_settings
import app.tandemforactual.ui.generated.resources.notifications_allow
import app.tandemforactual.ui.generated.resources.notifications_allowed_off
import app.tandemforactual.ui.generated.resources.notifications_allowed_on
import app.tandemforactual.ui.generated.resources.notifications_app_icon_badge
import app.tandemforactual.ui.generated.resources.notifications_app_icon_badge_detail
import app.tandemforactual.ui.generated.resources.notifications_bank_sync
import app.tandemforactual.ui.generated.resources.notifications_bank_sync_detail
import app.tandemforactual.ui.generated.resources.notifications_bills_detail
import app.tandemforactual.ui.generated.resources.notifications_break_through_focus
import app.tandemforactual.ui.generated.resources.notifications_break_through_focus_detail
import app.tandemforactual.ui.generated.resources.notifications_card_payments
import app.tandemforactual.ui.generated.resources.notifications_card_payments_detail
import app.tandemforactual.ui.generated.resources.notifications_days_ahead
import app.tandemforactual.ui.generated.resources.notifications_encrypted_details
import app.tandemforactual.ui.generated.resources.notifications_encrypted_details_off
import app.tandemforactual.ui.generated.resources.notifications_encrypted_details_on
import app.tandemforactual.ui.generated.resources.notifications_hide_amounts_note
import app.tandemforactual.ui.generated.resources.notifications_large_transactions
import app.tandemforactual.ui.generated.resources.notifications_large_transactions_detail
import app.tandemforactual.ui.generated.resources.notifications_money
import app.tandemforactual.ui.generated.resources.notifications_needs_review
import app.tandemforactual.ui.generated.resources.notifications_needs_review_detail
import app.tandemforactual.ui.generated.resources.notifications_off_note
import app.tandemforactual.ui.generated.resources.notifications_other_devices
import app.tandemforactual.ui.generated.resources.notifications_other_devices_detail
import app.tandemforactual.ui.generated.resources.notifications_overspending
import app.tandemforactual.ui.generated.resources.notifications_price_rise
import app.tandemforactual.ui.generated.resources.notifications_price_rise_detail
import app.tandemforactual.ui.generated.resources.notifications_quiet_hours
import app.tandemforactual.ui.generated.resources.notifications_quiet_hours_off
import app.tandemforactual.ui.generated.resources.notifications_quiet_hours_on
import app.tandemforactual.ui.generated.resources.notifications_receipt_photos
import app.tandemforactual.ui.generated.resources.notifications_receipt_photos_detail
import app.tandemforactual.ui.generated.resources.notifications_rejected_edits
import app.tandemforactual.ui.generated.resources.notifications_rejected_edits_detail
import app.tandemforactual.ui.generated.resources.notifications_sync_and_safety
import app.tandemforactual.ui.generated.resources.notifications_sync_reminders
import app.tandemforactual.ui.generated.resources.notifications_sync_reminders_detail
import app.tandemforactual.ui.generated.resources.notifications_turn_on
import app.tandemforactual.ui.generated.resources.notifications_year_review
import app.tandemforactual.ui.generated.resources.notifications_year_review_detail
import app.tandemforactual.ui.generated.resources.settings_notifications
import app.tandemforactual.ui.generated.resources.setup_alerts_bills
import app.tandemforactual.ui.generated.resources.setup_alerts_overspending_detail
import app.tandemforactual.ui.generated.resources.setup_alerts_uncategorized
import app.tandemforactual.ui.generated.resources.setup_alerts_uncategorized_detail
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun NotificationsScreen(
    state: AppState,
    onRequestNotificationPermission: (() -> Unit)?,
    onOpenNotificationSettings: (() -> Unit)?,
    notificationPermissionEnabled: Boolean?,
    onToggleNotificationPermission: ((Boolean) -> Unit)?,
    backgroundSyncSupported: Boolean,
    yearReviewOff: Boolean = false,
) {
    PageColumn {
        NotificationPermissionCard(
            onRequestNotificationPermission,
            onOpenNotificationSettings,
            notificationPermissionEnabled,
            onToggleNotificationPermission,
        )
        val askOnEnable: (Boolean) -> Unit = { on ->
            if (on && notificationPermissionEnabled != true) onRequestNotificationPermission?.invoke()
        }
        val alertsEnabled = notificationPermissionEnabled != false
        if (!alertsEnabled) InfoBubble(stringResource(Res.string.notifications_off_note))
        BackgroundAlertsNotice(state, backgroundSyncSupported)
        val switches = AlertSwitches(alertsEnabled, alertsEnabled && backgroundSyncSupported && state.backgroundSyncEnabled, askOnEnable)
        SyncAndSafetySection(state, switches)
        MoneyAlertsSection(state, switches)
        if (!yearReviewOff) AnnualReviewAlertsSection(state, switches)
        QuietHoursSection(state)
        if (state.privacyModeEnabled) InfoBubble(stringResource(Res.string.notifications_hide_amounts_note))
    }
}

/** The yearly reminder that opens this budget's annual review. */
@Composable
private fun AnnualReviewAlertsSection(
    state: AppState,
    switches: AlertSwitches,
) {
    SectionCard(stringResource(Res.string.notifications_year_review)) {
        ToggleRow(
            stringResource(Res.string.notifications_year_review),
            stringResource(Res.string.notifications_year_review_detail),
            state.yearReviewAlerts,
            enabled = switches.enabled,
        ) {
            state.yearReviewAlerts = it
            switches.askOnEnable(it)
        }
    }
}

/**
 * Which alert switches work now: [enabled] ones reach the person while Tandem is open, [background] ones only after a
 * background sync. One that is already on can always be turned off.
 */
private class AlertSwitches(
    val enabled: Boolean,
    private val background: Boolean,
    val askOnEnable: (Boolean) -> Unit,
) {
    fun backgroundEnabled(on: Boolean): Boolean = background || (enabled && on)
}

/** Sync reminders and alerts about edits that need attention. */
@Composable
private fun SyncAndSafetySection(
    state: AppState,
    switches: AlertSwitches,
) {
    SectionCard(stringResource(Res.string.notifications_sync_and_safety)) {
        ToggleRow(
            stringResource(Res.string.notifications_sync_reminders),
            stringResource(Res.string.notifications_sync_reminders_detail),
            state.syncReminders,
            enabled = switches.backgroundEnabled(state.syncReminders),
        ) {
            state.syncReminders = it
            switches.askOnEnable(it)
        }
        DividerLine()
        ToggleRow(
            stringResource(Res.string.notifications_needs_review),
            stringResource(Res.string.notifications_needs_review_detail),
            state.conflictReviewAlerts,
            enabled = switches.backgroundEnabled(state.conflictReviewAlerts),
        ) {
            state.conflictReviewAlerts = it
            switches.askOnEnable(it)
        }
        DividerLine()
        ToggleRow(
            stringResource(Res.string.notifications_rejected_edits),
            stringResource(Res.string.notifications_rejected_edits_detail),
            state.rejectedEditAlerts,
            enabled = switches.backgroundEnabled(state.rejectedEditAlerts),
        ) {
            state.rejectedEditAlerts = it
            switches.askOnEnable(it)
        }
        DividerLine()
        ToggleRow(
            stringResource(Res.string.notifications_other_devices),
            stringResource(Res.string.notifications_other_devices_detail),
            state.otherDeviceChangeAlerts,
            enabled = switches.backgroundEnabled(state.otherDeviceChangeAlerts),
        ) {
            state.otherDeviceChangeAlerts = it
            switches.askOnEnable(it)
        }
        DividerLine()
        ToggleRow(
            stringResource(Res.string.notifications_bank_sync),
            stringResource(Res.string.notifications_bank_sync_detail),
            state.bankSyncAlerts,
            enabled = switches.enabled,
        ) {
            state.bankSyncAlerts = it
            switches.askOnEnable(it)
        }
    }
}

/** The system notification permission, as a switch or as buttons to turn it on. */
@Composable
private fun NotificationPermissionCard(
    onRequestNotificationPermission: (() -> Unit)?,
    onOpenNotificationSettings: (() -> Unit)?,
    notificationPermissionEnabled: Boolean?,
    onToggleNotificationPermission: ((Boolean) -> Unit)?,
) {
    SurfaceCard {
        if (notificationPermissionEnabled != null && onToggleNotificationPermission != null) {
            ToggleRow(
                stringResource(Res.string.notifications_allow),
                if (notificationPermissionEnabled) {
                    stringResource(Res.string.notifications_allowed_on)
                } else {
                    stringResource(Res.string.notifications_allowed_off)
                },
                notificationPermissionEnabled,
                onChange = onToggleNotificationPermission,
            )
        } else {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = TandemSpacing.large, vertical = TandemSpacing.medium),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TandemSpacing.small),
            ) {
                Text(
                    stringResource(Res.string.settings_notifications),
                    modifier = Modifier.weight(1f),
                    color = tandemPalette.text,
                    fontSize = TandemTypography.compactBody,
                    fontWeight = FontWeight.Medium,
                )
                if (onRequestNotificationPermission != null && onOpenNotificationSettings == null) {
                    TandemActionButton(
                        stringResource(Res.string.notifications_turn_on),
                        TandemActionButtonTone.NEUTRAL,
                        onClick = onRequestNotificationPermission,
                    )
                }
                if (onOpenNotificationSettings != null) {
                    TandemActionButton(
                        stringResource(Res.string.nav_settings),
                        TandemActionButtonTone.NEUTRAL,
                        onClick = onOpenNotificationSettings,
                    )
                }
            }
        }
    }
}

/** Bill, overspending and large-transaction alerts. */
@Composable
private fun MoneyAlertsSection(
    state: AppState,
    switches: AlertSwitches,
) {
    SectionCard(stringResource(Res.string.notifications_money)) {
        BillAlertOptions(state, switches)
        DividerLine()
        ToggleRow(
            stringResource(Res.string.notifications_overspending),
            stringResource(Res.string.setup_alerts_overspending_detail),
            state.overspendingAlerts,
            enabled = switches.backgroundEnabled(state.overspendingAlerts),
        ) {
            state.overspendingAlerts = it
            switches.askOnEnable(it)
        }
        DividerLine()
        ToggleRow(
            stringResource(Res.string.notifications_price_rise),
            stringResource(Res.string.notifications_price_rise_detail),
            state.priceRiseAlerts,
            enabled = switches.backgroundEnabled(state.priceRiseAlerts),
        ) {
            state.priceRiseAlerts = it
            switches.askOnEnable(it)
        }
        DividerLine()
        ToggleRow(
            stringResource(Res.string.setup_alerts_uncategorized),
            stringResource(Res.string.setup_alerts_uncategorized_detail),
            state.uncategorizedAlerts,
            enabled = switches.enabled,
        ) {
            state.uncategorizedAlerts = it
            switches.askOnEnable(it)
        }
        if (appIconBadgeSupported) {
            DividerLine()
            ToggleRow(
                stringResource(Res.string.notifications_app_icon_badge),
                stringResource(Res.string.notifications_app_icon_badge_detail),
                state.appIconBadge,
                enabled = switches.enabled,
            ) {
                state.appIconBadge = it
                switches.askOnEnable(it)
            }
        }
        LargeTransactionAlerts(state, switches)
    }
}

/** Large-transaction alerts with their threshold, and amounts in alerts for encrypted budgets. */
@Composable
private fun LargeTransactionAlerts(
    state: AppState,
    switches: AlertSwitches,
) {
    DividerLine()
    ToggleRow(
        stringResource(Res.string.notifications_large_transactions),
        stringResource(Res.string.notifications_large_transactions_detail, state.formatCurrency(state.largeTransactionMinor)),
        state.largeTransactionAlerts,
        enabled = switches.backgroundEnabled(state.largeTransactionAlerts),
    ) {
        state.largeTransactionAlerts = it
        switches.askOnEnable(it)
    }
    RevealedOption(state.largeTransactionAlerts) {
        WrappingFilterPills(
            LARGE_TRANSACTION_STEPS.map { it to state.formatCurrency(it) },
            state.largeTransactionMinor,
            { state.largeTransactionMinor = it },
            amountLabels = true,
        )
    }
    if (state.selectedBudgetEncrypted) {
        DividerLine()
        ToggleRow(
            stringResource(Res.string.notifications_encrypted_details),
            if (state.encryptedAlertDetails) {
                stringResource(Res.string.notifications_encrypted_details_on)
            } else {
                stringResource(Res.string.notifications_encrypted_details_off)
            },
            state.encryptedAlertDetails,
            enabled = switches.enabled,
        ) { state.encryptedAlertDetails = it }
    }
}

/** Bill and card-payment reminders, with how early they arrive. */
@Composable
private fun BillAlertOptions(
    state: AppState,
    switches: AlertSwitches,
) {
    ToggleRow(
        stringResource(Res.string.setup_alerts_bills),
        stringResource(Res.string.notifications_bills_detail, billLeadLabel(state.billLeadDays)),
        state.upcomingBillAlerts,
        enabled = switches.enabled,
    ) {
        state.upcomingBillAlerts = it
        switches.askOnEnable(it)
    }
    RevealedOption(state.upcomingBillAlerts) {
        WrappingFilterPills(BILL_LEAD_DAY_CHOICES.map { it to billLeadLabel(it) }, state.billLeadDays, { state.billLeadDays = it })
    }
    AnimatedReveal(state.upcomingBillAlerts && timeSensitiveAlertsSupported) {
        Column {
            DividerLine()
            ToggleRow(
                stringResource(Res.string.notifications_break_through_focus),
                stringResource(Res.string.notifications_break_through_focus_detail),
                state.timeSensitiveBillAlerts,
                enabled = switches.enabled,
            ) { state.timeSensitiveBillAlerts = it }
        }
    }
    DividerLine()
    ToggleRow(
        stringResource(Res.string.notifications_card_payments),
        stringResource(Res.string.notifications_card_payments_detail, billLeadLabel(state.billLeadDays)),
        state.cardDueAlerts,
        enabled = switches.backgroundEnabled(state.cardDueAlerts),
    ) {
        state.cardDueAlerts = it
        switches.askOnEnable(it)
    }
    DividerLine()
    ToggleRow(
        stringResource(Res.string.notifications_receipt_photos),
        stringResource(Res.string.notifications_receipt_photos_detail),
        state.receiptPhotoAlerts,
        enabled = switches.backgroundEnabled(state.receiptPhotoAlerts),
    ) {
        state.receiptPhotoAlerts = it
        switches.askOnEnable(it)
    }
}

/** Whether and when notifications stay silent. */
@Composable
private fun QuietHoursSection(state: AppState) {
    val quiet = QuietHours.parse(state.quietHours)
    val quietSubtitle =
        when (quiet) {
            null -> stringResource(Res.string.notifications_quiet_hours_off)
            else -> stringResource(Res.string.notifications_quiet_hours_on, quietHoursLabel(quiet))
        }
    SectionCard(stringResource(Res.string.notifications_quiet_hours)) {
        ToggleRow(
            stringResource(Res.string.notifications_quiet_hours),
            quietSubtitle,
            quiet != null,
        ) { state.quietHours = if (it) QUIET_HOURS_PRESETS.first().encode() else "" }
        RevealedOption(quiet != null) {
            WrappingFilterPills(QUIET_HOURS_PRESETS.map { it to quietHoursLabel(it) }, quiet ?: QUIET_HOURS_PRESETS.first(), {
                state.quietHours = it.encode()
            })
        }
    }
}

private val BILL_LEAD_DAY_CHOICES = listOf(1, 3, DAYS_PER_WEEK)

private val LARGE_TRANSACTION_STEPS = listOf(10_000L, 25_000L, 50_000L, 100_000L)

private val QUIET_HOURS_PRESETS = listOf(QuietHours(22 * 60, 7 * 60), QuietHours(23 * 60, 6 * 60), QuietHours(21 * 60, 8 * 60))

@Composable
private fun billLeadLabel(days: Int): String = pluralStringResource(Res.plurals.notifications_days_ahead, days, days)

@Composable
private fun RevealedOption(
    visible: Boolean,
    content: @Composable () -> Unit,
) {
    val reduceMotion = tandemReduceMotion
    AnimatedVisibility(
        visible,
        enter =
            fadeIn(tandemMotionSpec(reduceMotion, TandemMotion.CONTROL_MILLIS)) +
                expandVertically(tandemMotionSpec(reduceMotion, TandemMotion.CONTENT_SIZE_MILLIS)),
        exit =
            fadeOut(tandemMotionSpec(reduceMotion, TandemMotion.CONTROL_MILLIS)) +
                shrinkVertically(tandemMotionSpec(reduceMotion, TandemMotion.CONTENT_SIZE_MILLIS)),
    ) {
        Box(Modifier.fillMaxWidth().padding(start = TandemSpacing.large, end = TandemSpacing.large, bottom = TandemSpacing.medium)) {
            content()
        }
    }
}
