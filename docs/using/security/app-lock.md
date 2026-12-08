# App lock

Lock Tandem behind biometrics, block edits, and see how encrypted budgets behave.

## Biometric unlock (Android and iOS)

Open **Settings → Security and privacy → Biometric unlock** to protect Tandem with your device’s fingerprint, Face ID, or screen lock on **both Android and iOS**:

- **Standard budgets**: Requires biometric or device authentication to open Tandem.
- **Encrypted budgets**: Tandem can store your budget’s encryption password in the device’s hardware-backed keystore / Keychain, protected by your biometrics. Once enabled, unlocking Tandem with biometrics also unlocks your encrypted budget automatically. Turning **Biometric unlock** off requires confirming with biometrics first and immediately deletes all saved budget passwords from this device.

### Lock after

While **Biometric unlock** is on, **Lock after** sets how long Tandem can stay in the background before it asks again: **Immediately**, **1 min** (the default), **5 min** or **15 min**. A short setting means checking another app, such as your bank's, makes you unlock again.

## Lock budget

When an encrypted budget is unlocked, tap the menu button in the Budget header and choose **Lock budget**. Tandem forgets the budget encryption password for this session. To open the budget again, enter the password, or use biometrics if **Biometric unlock** saved it.

## Lock editing (read-only mode)

Turn on **Settings → Security and privacy → Lock editing** to put Tandem into read-only mode on this device. Tandem asks you to confirm first and lists what it will hold back. While it’s on, you can browse budgets, accounts, and reports freely, and syncing still downloads changes made elsewhere, but nothing on this device changes the budget:

- Changes waiting in **Pending Changes** stay on this device, unsent, until you turn read-only off.
- Scheduled transactions aren’t posted from this device.
- Bank sync, automatic receipt photo clean-ups, and automatic exchange-rate updates pause.
- Transactions sealed for a locked encrypted budget stay sealed until read-only is off.
- Automations, Siri, Shortcuts, the watch, and notification actions such as **Undo** are refused.

A change you try in the app shows **Read-only is on — this change wasn’t saved**, with **Turn off** to open the setting. Changes refused outside the app, and changes a background sync left waiting, are summed up in one notification that updates in place; tap it to open the setting.

> **Note:** Banks only keep a limited history for bank sync (GoCardless access lasts 90 days). If read-only stays on for a long time, the oldest missed bank transactions may not be fetchable afterwards.

The sample budget is always read-only, and so is a budget on an Actual server release Tandem no longer supports.

## How encrypted budgets behave offline and in background sync

Actual’s end-to-end encrypted budgets use a separate **budget encryption password** (distinct from your Actual server sign-in password):

- **At rest**: Your local budget copy stays encrypted on this device.
- **Offline use**: Once unlocked in Tandem, you can view balances and save new edits offline just like any other budget. Edits are encrypted before leaving this device.
- **Background sync**: By default, Tandem forgets the budget password when the app closes, so encrypted budgets sync only while unlocked. On Android, if you explicitly turn on background sync for an encrypted budget, Tandem keeps a device-protected background sync key so scheduled syncs and authorized automations can run safely. See [Use Tandem offline and review conflicts](../offline-sync-and-conflicts.md) and [Automations](../automations/index.md) for details.
