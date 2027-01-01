# Sync status

![Sync Center with the pending changes and needs review counts](../images/screenshots/pages/page-sync-center-light.webp)

These labels show whether a change has reached your Actual server through
direct sync and whether you need to make a choice. (If you also run the optional
Tandem Extension Sync service, it syncs encrypted planning records separately
and does not handle budget edits.)

## Change statuses

- **Waiting to sync** (**Waiting** on a transaction): the change is saved on this device and is sent on the next sync.
- **Syncing** (**Sending** in history): Tandem is sending the change to Actual.
- **Status unknown** (**Unconfirmed** on a transaction): Tandem sent the change but didn't get a final answer. It may already be in Actual. Check its status before trying again. For a budget change, choose **Check Actual**, **Discard change** or, when the check can't tell, **Send again**. Until then, budget figures, widgets and the watch show the amounts last synced, without a budget amount, move, hold or rollover change whose status is unknown, so it never counts twice. One marked **Needs review** is left out too. See [Changes Tandem couldn't confirm](offline-sync-and-conflicts.md#changes-tandem-couldnt-confirm).
- **Needs review**: Actual changed or removed the same record while this edit was waiting. Compare the versions and choose what to keep. See [Review a conflict](offline-sync-and-conflicts.md#review-a-conflict) for transactions, and [When another device changed the same thing](offline-sync-and-conflicts.md#when-another-device-changed-the-same-thing) for budget and schedule changes.
- **Rejected** (**Change rejected**): the change wasn't applied, either because Actual refused it or because Tandem's own checks stopped it on this device, and the previous value stays. Open it to see why. See [Rejected changes](offline-sync-and-conflicts.md#rejected-changes).
- **Saved** or **Sent**: Actual confirmed the change.
- **Discarded**: the change was removed from this device before it reached Actual.
- **Undone**: you removed it yourself.
- **Replaced by a later edit**: a newer edit to the same transaction took its place.

## Where statuses show

- **Header**: under the budget name, such as **Synced just now**, **Synced 5 min ago**, **Waiting to sync · 2 changes**, **Syncing…** (**Syncing · 2,800 changes** while changes are being sent), **Couldn't sync**, **You’re offline** or **3 changes need review**. The cloud icon beside it turns to a crossed-out cloud as soon as this device loses its network, without waiting for a sync to fail. Tap it to open [Sync Center](sync-center.md).
- **Transactions**: a transaction with an unsent edit shows a small chip: **Waiting**, **Syncing**, **Unconfirmed**, **Rejected** or **Needs review**. Its details show a note you can tap.
- **Activity**: a card says how many changes are waiting to sync, whether transactions, budget amounts, schedules, categories, payees, notes or moves, the same number the header and Pending changes show (tap for [Pending changes](offline-sync-and-conflicts.md#pending-changes)) or need review (tap for Sync Center).
- **Budget**: a card appears when changes were **Rejected** or have **Status unknown**, with **Review** or **Check status**.
- **App Menu**: **Needs review** appears with a count while transactions need a decision.
- [Sync Center](sync-center.md): every status, with fixes.

## What to do

If a rejected budget change offers **Try again**, use it after the underlying
problem is fixed. If the app offers **Refresh budget** or **Check Actual**,
follow that action to get the latest information before deciding what to do.

Direct budget sync talks to your Actual server directly without a gateway
service. If [Sync Center](sync-center.md#server-update-notices) reports that
your Actual server or the optional gateway needs an update, update it or ask
your operator to [update extension sync](../deploy/upgrade.md). Install a
[newer app build](install/index.md) if Tandem itself is out of date.

Conflict choices need a connection to Actual and are complete only after Actual
confirms them. If this device goes offline, keep the item and reconnect before
trying again. Do not clear app data, uninstall, or sign out while changes are
pending, need review, or have an unknown status.

If Tandem finds that the budget saved on this device is damaged, it sets that
copy aside, downloads the budget again and says **Copy set aside**. Changes only
in that copy aren't in Actual. If Tandem can't read the copy for another reason,
such as a full device, it leaves the copy as it is. Free some space and try again.

Tandem keeps up to three copies it set aside for a budget. Once it has three,
**Download again** deletes only the oldest of them. A damaged copy isn't set
aside on its own then: it stays where it is, and Sync Center says Tandem can't
read it until you tap **Download again**.

See [Offline and conflicts](offline-sync-and-conflicts.md) for the full flow.
