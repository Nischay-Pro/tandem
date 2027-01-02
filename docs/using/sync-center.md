# Sync Center

![Sync Center showing the budget up to date, with pending changes, items to review and Sync now](../images/screenshots/pages/page-sync-center-light.webp)

Sync Center shows whether this device is in step with your Actual server, and helps when it isn't.

Open it from the sync status in the header, from **Sync Center** in the App Menu or the Accounts menu, or from **Settings → Sync preferences**. The settings icon in its header, **Sync settings**, opens [Sync preferences](bank-sync/bank-connections.md#configurable-sync-intervals).

With no budget open, it shows **Choose a budget** instead.

## What it shows

From top to bottom:

- **Server notices**: when your server needs an update. See [Server update notices](#server-update-notices).
- **Status**: the budget name, a heading such as **Up to date.**, and **Last synced** with when, or **Not synced yet**. See [Status headings](#status-headings).
- **What went wrong**: the full error, when the last sync failed. A later automatic sync that fails for another reason updates it.
- **Pending changes**: how many edits are saved on this device and not yet in Actual, apart from those under **Needs review**, or **No changes waiting to upload**. Tap it to open [Pending changes](offline-sync-and-conflicts.md#pending-changes), where a budget change that hasn't synced yet can be [discarded](offline-sync-and-conflicts.md#discard-a-waiting-budget-change).
- **Needs review**: how many changes need your decision, or **Nothing needs a decision**. Tap it to open the first one.
- The main button. See [Sync now](#sync-now).
- **Receipt photos waiting for your OK**: photos are past your age or storage limit and this device hasn’t deleted them. **Review** opens the **Receipt photos** page to keep or remove them. See [Receipt scanning](bank-sync/receipt-scanning.md#receipt-photos).
- **Receipt photos almost full**: when receipt photos use 90% or more of their storage limit. Past the limit the oldest photos are deleted, after you agree the first time. **Manage** opens the **Receipt photos** page in Settings. See [Receipt scanning](bank-sync/receipt-scanning.md#receipt-photos).
- **Needs review** list and **Fix sync problems**, when something needs attention. See [Fix sync problems](#fix-sync-problems).
- **Budgets**: when your server has more than one budget. See [Other budgets](#other-budgets).
- **Bank links**: each linked account. See [Bank links](#bank-links).
- **Extension sync**: whether your planning details sync through the optional [Extension Sync](tandem-extension.md) service. See [Extension sync](#extension-sync).
- **Sent from this device**: your transaction changes from the last 90 days. See [Sent from this device](#sent-from-this-device).
- **Start over**: see [Start over](#start-over).

For the sample budget, the status is **Saved on this device** and there's nothing to sync.

### Status headings

- **Syncing now**: getting the latest from Actual and sending your changes.
- **You're offline**: the device has no network. Tandem shows the budget saved on this device, and says how many changes will sync when you reconnect.
- **Can't reach** your server (named by its address), or **Can't reach Actual**: the device is online but the server didn't answer.
- **Couldn't finish syncing**: the last sync failed. Your saved copy and any waiting changes are still on this device.
- **Needs review**: one or more changes need a decision.
- **Ready to sync**: changes are waiting to be sent, or the budget hasn't synced yet.
- **Up to date**: everything is in sync.
- **Saved on this device**: this server no longer has the budget, or you can't open it there, so its changes can't sync.

### Sync now

The main button changes with the state:

- **Sync now**, or **Sync N changes** when changes are waiting.
- **Syncing…** while a sync runs.
- **Try connecting again** when the server can't be reached.
- **Try again** after a failed sync.

Some failures need another step first, and the button offers it:

- **Sign in again**: your sign-in expired or was refused. Opens sign-in, then returns to this page.
- **Check server address**: the address doesn't lead to a usable Actual server. Opens the server address screen.
- **Choose another budget**: the budget is gone from the server, or you can't open it. It shows as soon as Tandem knows, even before a sync fails. It also shows instead of **Download again** when the budget was reset while changes here still wait. Opens **Switch budget**, which says where [those changes are kept](offline-sync-and-conflicts.md#after-signing-in-again-or-when-a-budget-was-reset).
- **Download again**: the budget was reset in Actual, got a new encryption key, or is out of step. See [Start over](#start-over).

## Fix sync problems

Changes that need a decision are listed under **Needs review**, each with what changed and its status: **Needs review**, **Status unknown** or **Rejected**. Tap one to open it:

- A transaction marked **Needs review** opens the conflict review. See [Review a conflict](offline-sync-and-conflicts.md#review-a-conflict).
- A transaction marked **Status unknown** or **Rejected** opens its details. See [Changes Tandem couldn't confirm](offline-sync-and-conflicts.md#changes-tandem-couldnt-confirm) and [Rejected changes](offline-sync-and-conflicts.md#rejected-changes).
- A schedule action, such as **Skip** or **Post** a scheduled transaction, that is **Rejected** or **Status unknown** opens its review with the reason and **Discard change**. If [another device changed the same schedule later](offline-sync-and-conflicts.md#when-another-device-changed-the-same-thing), it opens a choice between the two.
- A budget change, such as an assigned amount or a category rename, opens its review. See [Budget changes](offline-sync-and-conflicts.md#budget-changes).

When something failed or needs a decision, **Fix sync problems** appears with a count on each row:

- **Try again**: sends unconfirmed edits again and retries bank links and planning sync.
- **Resolve conflicts**: choose which version to keep. See [Offline and conflicts](offline-sync-and-conflicts.md).

## Other budgets

**Budgets** lists every budget on your Actual server and where its sync stands, so a second budget doesn't fall behind unnoticed:

- **Synced** with when, plus how many changes are waiting or need review.
- **Not on this device yet**: never opened here.
- **Encrypted · Open it to sync**: locked until you open it.
- A **Needs attention** badge when its last sync failed or changes need review, or **Changes waiting** when some wait to sync.

The open budget is marked **Open**. Tap another to open **Switch budget**.

## Bank links

**Bank links** lists each linked account with its provider and **Synced** with when, **Not synced yet**, or **Failed** with the reason. The heading says **All linked accounts are healthy** or how many links need attention.

Each link has a badge: **Linked to a bank**, **Bank sync is behind** when it hasn't synced for more than three days, or **Bank sync failed**. Tap **Manage** or a link to open bank connections. See [Bank sync](bank-sync/bank-connections.md).

## Extension sync

This row shows where the optional extension service stands for this budget's planning details. It includes problems [background sync](bank-sync/bank-connections.md#planning-details-sync) ran into while Tandem was closed, until the next sync in the app:

- **Not running on your server**: savings goals and debt details stay on this device. Your budget syncs with Actual as usual.
- **Off on this device**: you turned planning sync off in [Sync preferences](bank-sync/bank-connections.md#planning-details-sync).
- **Planning details synced**.
- **Waiting for Tandem Extension Sync**, **Tandem Extension Sync is busy**: they sync on a later try.
- **Waiting for your WebDAV folder**: planning details sync through a WebDAV folder, which Tandem couldn't reach. They sync on a later try.
- **Waiting for your folder**: a file in the chosen iCloud Drive or device folder isn't on this device yet. They sync on a later try.
- **WebDAV sign-in rejected**: the WebDAV server turned down the saved username or password. Tap the row and set up WebDAV again.
- **Can't open the planning folder**: Tandem lost permission to the folder you picked. Tap the row and pick it again.
- **Planning folder not found**: the folder was moved or deleted, or WebDAV is no longer set up. Tap the row and pick or set up a folder again.
- **Sign in again to sync planning details**: your Actual sign-in expired.
- **Tandem Extension Sync can't open this budget**.
- **Your WebDAV folder is full**: new changes stay on this device. Free up space on the server, and they sync on a later try.
- **Planning storage on your server is full**: new changes stay on this device. Tap the row to open **Receipt photos** and choose a lower storage limit, or ask whoever runs the server to raise it.
- **Needs your recovery key**: another device already shares planning details for this budget. **Scan QR code** under the row opens the scanner for the QR code that device shows under **Show as QR**, and **Enter recovery key** opens the key field. Both are on the [Planning recovery key](security/app-lock.md#planning-recovery-key) page in Settings, which the row also opens. They aren't offered while read-only is on. An encrypted budget shows them too while its planning key is still wrapped under a recovery key, as before Actual encrypted it, until a device that already syncs planning details re-wraps it under the budget's own key. See [How encryption keys work](tandem-extension.md#how-encryption-keys-work). If no device you have holds the key, **Start over without the recovery key** below it deletes the planning details synced so far and syncs this device's again under a new key. See [If you lose every device](tandem-extension.md#if-you-lose-every-device).
- **Needs the current budget password**: the shared planning key is wrapped under a budget encryption key this device doesn't have open: the budget isn't unlocked on this device yet, or someone changed the budget's password in Actual. Tap the row to download the budget again and unlock it with the current password. No recovery key is offered, since none would help. The row can't be tapped while read-only is on, while a sync is running, or while you're signed out. While this device already has the budget open with the current password, it shows **Planning details use an older budget password** instead.
- **Planning details use an older budget password**: the shared planning key is still wrapped under an older budget password, while this device has the budget open with the current one. A device that already syncs planning details moves it under the current password the next time it opens the budget, and this device then syncs on its own. If no such device is left, **Start over without the recovery key** below the row deletes the planning details synced so far and syncs this device's again under a new key, after you confirm. See [If you lose every device](tandem-extension.md#if-you-lose-every-device) and [How encryption keys work](tandem-extension.md#how-encryption-keys-work).

## Sent from this device

This list shows transactions you added, edited or deleted on this device in the last 90 days, with the amount and when. The first eight show. Tap **Show all** for the rest.

Each one has a status: **Sent**, **Waiting**, **Sending**, **Unconfirmed**, **Needs review**, **Rejected**, **Replaced by a later edit**, **Discarded** or **Undone**. See [Sync status](sync-status.md).

## Server update notices

Notices at the top say when part of your server should be updated:

- **Tandem Extension Sync … update available**: this app is newer than Tandem Extension Sync on your server.
- **Actual server … is older than Tandem supports**: Tandem supports the three latest Actual releases. On an older server the budget is read-only until you update Actual, then editing unlocks by itself.
- **Support for Actual … ends soon**: your server runs the oldest supported release. The next Tandem update that adds a newer Actual release drops it.
- **Your server runs Actual …, which is newer than the version Tandem was checked with**: some things may differ from Actual until Tandem catches up. Everything keeps working. It also shows on Budget. Dismiss it and it stays away until your server moves to another newer version.

Tandem only tells you; it never updates your server.

## Start over

If this device's copy stays out of step with Actual, tap **Reset sync state** under **Start over**.

1. Tandem asks **Download this budget again?** and says whether any changes aren't in Actual yet.
2. Tap **Download again**, or **Keep this copy** to stop.

Tandem sets this device's copy aside as a backup, downloads a fresh one, and returns to the budget. An encrypted budget asks for its password first. Changes waiting to sync are sent again after the download. Changes that need review or were rejected keep their status. A budget or schedule change the old copy already applied is never sent again, so it never counts twice: once Actual has it, it is finished. If only the old copy has it, or Tandem can’t tell, the change waits for review. Check your budget, then decide what to do with it.

If this device's copy holds changes it saved but couldn't upload yet, the dialog says how many. After an update it may not know until the next sync, and then says that some changes may be saved only here. It says the same when it can't read the copy. Tandem tries to send them first. Any it can't send stay only in the copy it sets aside. Tandem keeps the three newest copies it set aside, and removes them with the budget. With three already kept, **Download again** deletes the oldest; if copies set aside may hold changes Actual never got, Tandem says so first.

If the copy still has changes that Actual can take later, and they can't be sent right now, nothing is downloaded. Only a copy that can never upload again, for example after a sync reset or a new password in Actual, is replaced anyway. If the server answers and just doesn't take the changes, Tandem asks **Download anyway?** **Download anyway** leaves those changes in the old copy, so they may be missing from Actual. Of those Tandem can name, budget and schedule changes wait for review, and entries are sent again automatically; a change that never reached the copy is simply sent after the download. When the server can't be reached at all, Tandem only says so.

Plans in an encrypted budget, such as goals and debts, make Tandem keep them in its copy on this device, and it needs the budget unlocked for that too.

For an encrypted budget, Tandem must be able to read those changes first. If it can't, the dialog asks you to unlock the budget, or lock and unlock it again, and **Download again** stays off.

If the server no longer has this budget and changes here still wait, Tandem keeps this device's copy as it is and opens **Switch budget** instead. The same goes for an encrypted budget with plans, and the dialog says so. See [When a budget was reset](offline-sync-and-conflicts.md#after-signing-in-again-or-when-a-budget-was-reset).

**Start over** isn't offered while [read-only](security/app-lock.md#lock-editing-read-only-mode) is on, or when this device isn't signed in.
