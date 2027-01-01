# App lock

![Privacy and security settings with Biometric unlock, Lock editing and the privacy switches](../../images/screenshots/pages/page-security-light.webp)

Lock Tandem behind biometrics, block edits on this device, and see how encrypted budgets lock and unlock. The settings on this page are in **Settings → Privacy and security → App access** unless it says otherwise.

## Biometric unlock (Android and iOS)

**Biometric unlock** protects Tandem with your device's fingerprint, face unlock, Face ID, Touch ID or screen lock, on both Android and iOS.

1. Open **Settings → Privacy and security**.
2. Turn on **Biometric unlock**.
3. Confirm with your fingerprint, face or device lock when your device asks.

Tandem then asks for your device lock each time it starts, and again after it has been in the background for the **Lock after** time. An encrypted budget asks to be unlocked with its own password or biometrics instead, and that counts for the app lock too. If you choose another budget from there, Tandem asks for your device lock first. With no server and no budget or budget copy on the device, such as after **Sign out and erase data**, it doesn't ask. **Biometric unlock** stays on and asks again once there is one.

When the switch can't be turned on, its description says why:

- **Set up a screen lock on this device first**: the device has no screen lock.
- **Not available on this device**: the device can't check biometrics at all.

To turn it off, switch off **Biometric unlock** and confirm with your biometrics. Budget passwords you saved behind biometrics stay saved, because each budget has [its own choice](#open-an-encrypted-budget-with-biometrics). If the check fails, the reason shows under the switch.

### Open an encrypted budget with biometrics

**Use biometrics to unlock this budget** saves the open budget's encryption password on this device, in the Android Keystore or the iOS Keychain, protected by your biometrics. From then on your fingerprint or face opens that budget instead of the password. It's separate from **Biometric unlock**: neither turns the other on or off, and each encrypted budget has its own choice.

Tick it when you unlock the budget, or turn it on here while the budget is open. If the password can't be saved, the switch stays off and says **Couldn't save the password on this device, so this stays off. Try again.** Closing the prompt shows no message. Turning it off removes that budget's saved password. If the saved password stops working, for example after the password was changed in Actual or you added a fingerprint to the device, Tandem asks for the password and saves the new one if the box is ticked.

It needs strong biometrics, not only a PIN or a face unlock your device rates as weak. Without them the switch says **Set up fingerprint or secure face unlock on this device first**.

If you used **Biometric unlock** with an encrypted budget before the two were separate, both stay on.

### Lock after

**Lock after** shows while **Biometric unlock** is on or an encrypted budget is open. It sets how long Tandem can stay in the background before it asks again: **Immediately**, **1 min** (the default), **5 min** or **15 min**. Time while your device sleeps counts too, and changing its clock makes no difference. A short setting means checking another app, such as your bank's, makes you unlock again.

The same time applies to an unlocked encrypted budget, even with **Biometric unlock** off: once Tandem has been in the background that long, it forgets the budget encryption password and the budget asks to be unlocked again.

## Unlock screens

With **Biometric unlock** on and a standard budget open, Tandem opens on **Tandem is locked.** Your device's prompt appears on its own. If you cancel it, tap **Unlock** to try again. Nothing behind the lock screen is shown, read aloud or opened until you pass it.

An encrypted budget opens on **Unlock your budget.** instead:

- With a saved password, the button reads **Unlock with** followed by your fingerprint, face, Face ID or Touch ID. Tap **Use password instead** to type the password.
- Without one, enter the **Budget encryption password** and tap **Unlock**. Tick **Use biometrics to unlock this budget** to save it behind your biometrics for next time. If a password is already saved, **Use biometrics instead** goes back to it.
- Tap **Choose another budget** to leave this one locked and open a different budget.

When your face, fingerprint, passcode or budget password isn't accepted, the lock screen gives a short shake and your phone a short buzz, each time you try. A cancelled prompt, biometrics that aren't available or a missing connection don't shake. With **Reduce motion** on, only the buzz plays.

When you pick an encrypted budget from the budget list, Tandem asks for its **Budget encryption password** the same way and opens it with **Unlock budget**. **Don't have this password?** explains that whoever turned on encryption in Actual chose it, and neither Tandem nor your server can reset it.

If the password doesn't open the budget, Tandem says why:

- **That budget encryption password didn't unlock this budget. It may have changed in Actual.**
- **Saved password no longer works.** Tandem asks for the current password, and replaces the saved one when you unlock the budget.
- **Wrong password. Changes waiting on this device are kept.** Changes waiting on this device are kept, and so is a saved password.
- **Connect to the internet to unlock for the first time.** Tandem checks a new password with Actual, and also when this device no longer has the details to check it. After one online unlock, the same password also opens the budget offline.
- **Sign-in ended.** This device no longer has the details to check it. Tap **Choose another budget** to sign in again.
- **Too many incorrect passwords. Try again in a few minutes.**
- **Tandem can't read this budget's encryption key. Update Tandem, then try again.** The password isn't the problem. A newer Actual made the key in a way this version of Tandem doesn't know, or the key on the server is damaged. Your saved password is kept.

After 5 wrong passwords in a row, Tandem makes you wait 30 seconds before the next try, and the button counts down (**Try again in** a number of seconds). Each further 5 wrong tries waits longer: 2 minutes, then 10 minutes, then 30 minutes. Changing your device's date or time doesn't shorten the wait, and restarting the device starts it again. A correct password resets the count.

### After a new encryption key in Actual

Actual can ask you to make a new encryption key for a budget. Doing that replaces the budget on your server, so this device's copy can't sync any more:

1. Open **Switch budget** and pick the budget again. Tandem asks for the password because it's a new key: enter the one chosen when the key was made, even if you unlocked the old copy with another.
2. [Saved transactions](../automations/encrypted-budgets.md#when-a-saved-transaction-cant-be-added) that were waiting move to the new budget when the password is the same. If it changed, the old password has to be set again in Actual.
3. Changes that were still waiting stay in the old copy, unsent. See [When a budget was reset](../offline-sync-and-conflicts.md#after-signing-in-again-or-when-a-budget-was-reset).

New keys take longer to check than older ones, so unlocking can take a little longer on an older device. If it takes more than a few seconds, tap **Cancel** to stop waiting, or **Choose another budget** to use a different one meanwhile.

### When this device's copy was opened with a different password

An earlier version of Tandem could make this device's copy of a budget with a password that wasn't the budget's own. If you enter the right password, Tandem says so and asks for the **Other password**, the one the copy was last opened with. It says whether the copy has changes that weren't sent to Actual, may hold goals and plans saved only on this device, or how many saved transactions are waiting there:

- Tandem tries a password kept for background sync and your saved password first, if there are any. Either way, a password kept for background sync that isn't the budget's own is forgotten, and background sync stops until you turn it on again.
- When the other password opens the copy, the copy takes the budget's right password. Your changes, goals and plans stay as they were, and the other password stops working.
- If you don't know it, tap **Open without the old copy** and confirm. Tandem downloads the budget again. The old copy stays on this device, locked, and Tandem can't open it for you later. Saved transactions that were waiting can't be read afterwards. It's deleted when you remove the budget or erase Tandem's data. Tandem warns you first whenever something you do would delete it.

## When a saved sign-in or key can't be read

On Android, what Tandem saves is sealed with a key in the Android Keystore. If the device no longer has that key, for example after a tool moved the app's data back, what was sealed can't be read again. Tandem asks for what it needs instead:

- You sign in again, with any custom headers. If background sync is on, it says so once.
- Other saved servers and the WebDAV backup password have to be entered again.
- A budget password saved for background sync is asked for again, and linked watches need linking again.
- A planning recovery key is needed again to open shared planning details. Settings shows a key only once it is known to fit. Planning details kept only on this device can't be opened.
- A backup passphrase has to be set again. Automatic backups wait until then and never save an unencrypted copy instead.

## Lock budget

When an encrypted budget is unlocked, tap the menu button in the Budget header and choose **Lock budget**. Tandem closes the budget and forgets its encryption password for this session. To open the budget again, enter the password, or use biometrics if you saved it.

## Encrypted budget

The **Encrypted budget** row at the end of **App access** in **Settings → Privacy and security** shows the open budget's state:

- **Not used by this budget**: the budget isn't encrypted in Actual.
- **Unlocked**: **Unlocked for this session**.
- **Locked**: **Enter the budget encryption password to open it**.

## Lock editing (read-only mode)

Turn on **Settings → Privacy and security → Lock editing** to put Tandem into read-only mode on this device. Its description reads **Blocks budget changes on this device**.

Tandem asks **Turn on read-only?** first and lists what it will hold back. The list shows how many changes are waiting to sync, if any, and the bank history warning only when the budget has linked bank accounts. Tap **Turn on** to confirm. Turning it off needs no confirmation.

While it's on, you can browse budgets, accounts and reports freely, and syncing still downloads changes made elsewhere, but nothing on this device changes the budget:

- Changes waiting in **Pending Changes** stay on this device, unsent, until you turn read-only off.
- Scheduled transactions aren't posted from this device.
- Bank sync and automatic clean-ups, such as receipt photo clean-ups and exchange-rate updates, pause.
- Transactions sealed for a locked encrypted budget stay sealed until read-only is off.
- Automations (Siri and Shortcuts on iOS, apps such as Tasker on Android), the watch and notification actions such as **Undo** are refused.

A change you try in the app shows **Read-only is on — this change wasn't saved.**, with **Turn off** to open the setting. Changes refused outside the app, and changes a background sync left waiting, are summed up in one **Read-only is on** notification that updates in place. Tap it to open the setting.

> **Note:** Banks only keep a limited history for bank sync (GoCardless access lasts 90 days). If read-only stays on for a long time, the oldest missed bank transactions may not be fetchable afterwards.

The sample budget is always read-only. So is a budget on an Actual server release Tandem no longer supports: **Lock editing** then reads **Locked until your Actual server is updated**. A budget from another server you've [added](../install/connect.md#add-another-server) is read-only until you switch to that server.

## Planning recovery key

**Planning recovery key** shows in **Settings** under **Privacy and security** when the open budget isn't encrypted and planning sync is on. It's marked **Needs attention** until you save the key, and while this device needs another device's key. Tap it to open the **Planning recovery key** page. On a tablet or wide window, the page opens beside the Settings list.

![Planning recovery key page with the key, the reminder to save it and an explanation of what the key opens](../../images/screenshots/pages/page-planning-recovery-key-light.webp)

Under **Your recovery key**, the page explains what the key is for. Tap **Planning recovery key** to see this device's key as 8 groups of 8 characters (screenshots of it are blocked on Android). With [biometric unlock](#biometric-unlock-android-and-ios) on, the key stays hidden until you tap **Show recovery key** and Tandem checks your fingerprint, face or device lock, the same as for the QR code. If this device can't run that check, Tandem says so and keeps the key and the QR code hidden. It never shows them without the check while biometric unlock is on. If the budget is encrypted or planning sync is off, the page says the budget doesn't use a planning recovery key. An encrypted budget whose planning key is still wrapped under a recovery key, as before Actual encrypted it, still lists **Planning recovery key** in Settings, and this page shows **Scan QR code** and **Enter recovery key**, until a device re-wraps the key under the budget's own key. **Lost a device? Replace this key** isn't offered on encrypted budgets. An encrypted budget whose planning key is under a different budget password, as after a password change in Actual, doesn't offer the recovery key: unlock the budget with its current password instead.

- **Show as QR** shows the key as a QR code for a new device to scan. The code stays hidden until you tap **Show QR code**. With [biometric unlock](#biometric-unlock-android-and-ios) on, Tandem asks for your fingerprint, face or device lock first. While it's shown, the screen turns up to full brightness, screenshots and screen recordings of it are blocked on Android, and on iPhone and iPad the code is covered while the screen is recorded or mirrored. The code is dark on light in both light and dark themes, so cameras read it reliably. **Or enter the key manually** shows the same key as 8 groups of 8 characters. The code holds only a version, the key and a short tag that tells budgets apart, never your server password or budget name. The row isn't offered while this device needs another device's key.
- To add a device, tap **Scan QR code** on the new device and point it at **Show as QR** on a device you already use. Tandem asks for the camera only then, after saying it uses the camera just to read the code. If you turn the camera down, or the device has none, **Enter recovery key instead** is right there. The scanner keeps nothing of the codes it reads, and stops reading once it has the key. A code for another budget shows **This QR code is for another budget.**, and one from a newer Tandem asks you to update. Or enter the key under **Key from another device** and tap **Use this key**. Tandem asks for all 64 characters. Either way, Tandem checks the key before keeping it, and says **Recovery key added. Planning details sync on this device now.** once it opens the synced planning details.
- While this device needs another device's key, the page starts with **Scan QR code** and **Enter recovery key**. The same two actions show in the [Sync Center](../sync-center.md#extension-sync), at the end of setup, and in the notice at the top of the main screens.
- **Lost a device? Replace this key** makes a new key. The lost device can't read anything synced from then on, so enter the new key on every device you still use. It works only on a device that still syncs with the current key, and isn't offered while read-only is on or while this device still has the budget open with its Actual password, as right after encryption is turned off in Actual. If the key can't be replaced, the page says why and what to do next.
- **Save your recovery key** shows until you tap **I’ve saved it**, with **Copy key** and **Share key** to put the key in a password manager. With biometric unlock on, the key, **Copy key** and **Share key** show only after **Show recovery key** and the same check. Tandem also asks after planning details first sync for the budget, but only once for each recovery key. **Copy key** marks the copy as sensitive, so the system hides its preview. Encrypted budgets don't need a recovery key: the budget's Actual password unlocks planning details on a new device. When encryption is turned off in Actual, a device that syncs planning details moves them under a new recovery key, and Tandem asks you to save that key.
- **Start over without the recovery key** shows when planning sync needs a recovery key that no device you have holds, such as after losing every device. After you confirm, the planning details synced so far are deleted, this device's own planning details sync again under a new key, and the new recovery key shows to save. See [If you lose every device](../tandem-extension.md#if-you-lose-every-device).

See [Extension Sync](../tandem-extension.md#how-encryption-keys-work) for how the keys work.

## How encrypted budgets behave offline and in background sync

Actual's end-to-end encrypted budgets use a separate **budget encryption password** (distinct from your Actual server sign-in password):

- **At rest**: Your local budget copy stays encrypted on this device.
- **Offline use**: Once unlocked in Tandem, you can view balances and save new edits offline just like any other budget. Edits are encrypted before leaving this device.
- **Background sync**: By default, Tandem forgets the budget password when the app closes or locks, so encrypted budgets sync only while unlocked. On Android, if you explicitly turn on background sync for an encrypted budget, Tandem keeps a device-protected background sync key so scheduled syncs and authorized automations can run safely. See [Use Tandem offline and review conflicts](../offline-sync-and-conflicts.md) and [Automations](../automations/index.md) for details.
