# Offline use and conflicts

![Sync Center with the Pending changes and Needs review counts and Sync now](../images/screenshots/pages/page-sync-center-light.webp)

For people using Tandem on a phone or tablet. The local budget works offline
after it has synced successfully on this device once.

## What happens when you save

Tandem saves supported changes on this device first. When Actual is reachable,
Tandem sends the change directly to your Actual server and waits for Actual to
confirm it. The change stays in **Pending changes** while Tandem waits for
confirmation. If the connection drops after you send an edit, it may already
have reached Actual. Check its status before trying again.

![Offline sync outbox and conflict states](../images/diagrams/offline-sync-flow-light.svg)

Tandem tries again when you sync, return to the app, or the connection returns.
The device may defer background work, so use **Sync now** when you need it to
try now. See [Sync status](sync-status.md) for the labels shown in the app.

## Pending changes

**Pending changes** lists the edits saved on this device that Actual hasn't confirmed yet. Open it from **Pending changes** in [Sync Center](sync-center.md), or from the waiting-changes card in Activity. Every count of waiting changes, in Sync Center, **Local data**, the budget lists and the confirmations before you remove a budget or download it again, counts the edits you made: changing one transaction is one change, however many details it touches. What Tandem saved itself, such as a schedule it posted, counts too until Actual has it, so nothing says it is up to date before then.

- Planning changes waiting for [Extension Sync](tandem-extension.md) are listed under **Tandem extension**, each with an **Extension** label. Tap one to open Change history.
- The heading says **Pending changes.** with how many are waiting, **Nothing waiting to sync.** when only changes needing review are left or the server can't be reached, or **All caught up.** when every change is in Actual.
- Changes are grouped under **Activity** (transactions), **Scheduled** (schedule actions such as skip or post) and **Budget** (assigned amounts, categories, accounts, payees and other budget edits). Each row shows what changed, such as the new amount, category, payee or date. Budget amount changes show the old and new amount.
- A category delete with a transfer category says what moves there. A category marked as an expense reads like **Delete · moves its transactions and budget to Rent**. A category marked as income moves its transactions only, whatever group it's in, as in Actual, so it reads **Delete · moves its transactions to Salary**. A group delete names where its categories' transactions and budget go. A delete without a transfer category says only **Delete**. Transactions and split parts that wait to sync in a deleted category go to its transfer category too, in the figures and when they're sent, as Actual does. A category deleted without one, or into a category that was deleted too, still asks you to choose another.
- Tap a transaction or budget change to see its status. Tap a schedule action to open it in Schedules, or its review when it was rejected or its status is unknown.
- To drop a budget change that hasn't synced yet, open it and tap **Discard change**. See [Discard a waiting budget change](#discard-a-waiting-budget-change).
- **Sync N changes** sends them now. While the device is offline, the page says the changes sync when you reconnect, and the button reads **Try connecting again**. If a sync fails, the reason shows above the button. For a budget that [is no longer on the server](#after-signing-in-again-or-when-a-budget-was-reset), it says they can't sync, and there is no sync button.

When nothing is waiting but some changes need a decision, tap **Review in Sync Center**.

## What works without a connection

- **Budget, accounts, activity, search, and reports**: read the budget and transactions saved on this device. First sign-in, opening a budget never synced here, or refreshing from Actual needs a connection.
- **Transactions**: add, edit, and delete locally. New transactions can use a payee or account that is still waiting to sync. Actual must confirm the change before Tandem marks it synced.
- **Payees, categories, and budget plan**: queue supported payee, category, group, and assigned-amount changes. Actual must confirm queued changes before other devices see them. Until then, budget amounts, templates, **Move money** and rollover changes waiting for an earlier month already show in the months after it, as Actual carries them: each category's balance, **To Budget**, last month's overspent and available funds follow. A rollover change applies from its month on, until the next one. A hold limits what its month can move out of **To Budget**, but as in Actual it doesn't change later months.
- **Accounts**: queue supported account creation, rename, close, reopen, and order changes. Actual must confirm the change.
- **Schedules**: view saved schedules, create new schedules, and queue edits, deletes, posts, and skips. Actual must confirm queued actions.
- **Statement import**: parse CSV, TSV, Excel, OFX, QFX, QIF, and CAMT files on-device, match duplicates against the local budget copy, and queue the import. Actual must confirm the queued import before other devices see it.
- **Bank sync and budget discovery**: keep using a previously synced budget. Sign-in, finding budgets, and bank sync through Actual need a connection.
- **Encrypted budgets**: read and unlock a previously synced encrypted budget offline on both Android and iOS. Exchanging new sync messages with Actual needs a connection.

The local copy belongs to the server and Actual account used to sign in. A
different account cannot use it, and it stays here, hidden, until its owner
[signs in again](security/server-connections.md#several-people-on-one-device). For details about what Actual and this device
can read, see [data and privacy](../concepts/architecture-and-trust.md).
Both Android and iOS can optionally save the budget password with biometric
protection and support optional background sync for encrypted budgets.

## After signing in again, or when a budget was reset

If your sign-in expires, waiting changes stay on this device. Sign in to the same server, open the budget again, and they sync.

If the budget itself was reset, replaced or deleted on the server, your waiting changes have nowhere to go. Tandem never sends them to another budget. It keeps them, unsent, in this device's saved copy:

1. **Switch budget**, and the budget list after you sign in, say that some of your changes didn't finish syncing. The copy that holds them keeps the budget's last known name and says **Needs review** with an orange dot.
2. Open that copy, then **Sync Center**. **Pending changes** and **Needs review** list what you changed.
3. Open the new budget. If a change is missing there, enter it again. A change that was being sent when the budget was replaced may already be in it.
4. Remove the changes you no longer need from the old copy: open one and tap **Discard change** for a budget change, which also takes everything in a new category group, or **Remove edit** for a transaction or schedule change. Tandem warns you when Actual may already have it.

The old copy can't be removed, and **Sign out and erase data** and switching servers stay blocked, until its changes are gone.

## Review a conflict

Actual may have changed or deleted a transaction while this device had another
edit waiting. Tandem keeps the local edit and marks it **Needs review** so you
can compare the versions and choose what to keep. Nothing is discarded until you choose a version.

Open conflicts from **Needs review** or **Resolve conflicts** in [Sync Center](sync-center.md#fix-sync-problems), from **Needs review** in the App Menu, or from the note on the transaction. The **Needs review.** list shows each transaction with its date, amount, account and category. Tap one, or **Review first change**.

1. Read the summary. The heading says **Change 1 of 3** (or similar) and whether the transaction changed in both places or was deleted in Actual. The details card shows your version, and each field you edited shows what it was before.
2. Read why. A line such as **Actual changed the amount and date while your edit was waiting.** names what changed in Actual. Other reasons include a deletion in Actual, a changed transfer or split, or a transaction that already exists.
3. Tap **What changed?** to compare each field side by side: **This device** and **Actual**.
4. Choose a card:
   - **This device**: your edit, with the fields you changed. If Actual deleted the transaction, this card says **Can't be kept because Actual deleted this transaction** and can't be chosen. If your edit was a delete, it says **Remove this transaction from Actual**.
   - **Actual**: the version in Actual, or **Already removed in Actual**. If this device deletes a transaction Actual changed, the card lists what Actual changed.
   - For a split, each card lists the lines that differ, with their category, amount and note. A line the other version doesn't have reads **Not in this version**. Hide amounts and Hide names apply to these lines.
5. Tap **Keep this version** (or **Delete transaction** when keeping your delete) and confirm:
   - Keeping your edit asks **Replace Actual's version?** Your edit overwrites the version in Actual, including any change someone else made there. Tap **Replace**.
   - Keeping your delete asks **Delete transaction?** It's removed from Actual for everyone on this budget. Tap **Delete transaction**.
   - Keeping Actual's version asks **Discard your edit?** Tandem checks Actual's latest version, then removes your edit from this device. Actual isn't changed. Tap **Discard edit**.
6. Keep Tandem open until Actual confirms the choice. **Choice saved.** then says how many are left. Tap **Review next change**, or **Back to Sync Center** when none are left.

Only that one transaction is replaced.

Tandem checks Actual's latest version before you choose. While it can't, the card is labeled **Last synced Actual** and Tandem says **Showing the last synced version. It’s checked again before applying.** If no Actual version is saved on this device yet, connect and tap **Check again**. If Actual changes the transaction again while you review, Tandem says **Actual changed again**. Tap **Review latest version** before choosing.

Choices aren't offered while [read-only](security/app-lock.md#lock-editing-read-only-mode) is on.

**Check:** you can decide a transaction conflict while the device is offline.
Tandem uses the version you reviewed, shows **Saved. Tandem sends it when you’re
back online.**, and sends your choice once you reconnect. If Actual changed the
transaction in the meantime, Tandem asks again. If the status is unknown, check
the edit status before trying again or removing the edit. See
[Sync status](sync-status.md).

## When another device changed the same thing

A budget or schedule change can wait on this device for days. If another device changes the same thing in the meantime, such as the same category's amount or the same note, Tandem doesn't replace that newer change when it sends yours. Your change moves to **Needs review**, the budget shows Actual's newer value, and your other changes keep syncing. Deleting a category, schedule, payee or account works the same way when another device changed it since.

Open it from [Sync Center](sync-center.md#fix-sync-problems). For an amount, a note, a name or a schedule edit, the screen shows both versions. Then choose:

- **Use my change**: puts your change back in line, to replace the newer one. It works offline too. If something else changes before it's sent, Tandem asks again.
- **Keep Actual's version**: discards your change, after you confirm.

Tandem doesn't ask when both changes set the same value, when you had already seen the other change, or when you've since changed the same thing again yourself. Then only your last change counts, unless a change made in between works from the first, such as Apply templates after a category note. Then Tandem still asks. **Undo** also answers it: your change is dropped, and nothing is sent.

Some changes write several of a month's amounts: **Copy last month**, templates, moving money and holding money. While one of them needs review, your later changes to that month's amounts wait behind it, so they end up in the order you made them. Copy last month and templates also read the months before theirs, so amounts for earlier months wait behind them too. Deleting a category or group into another category adds its amounts there in every month, and changing the budget type affects them all, so then your later amounts for any month wait. **Apply templates** and changes to category notes wait for each other too, since templates can be read from the notes. The waiting changes are sent once you choose.

Tandem compares when each change was made, so set the date and time automatically on your devices. It can't always tell:

- If the other device was offline too and syncs after this one, your change was already sent and stays.
- After **Download again**, or when the budget was reset, there may be no history to compare with. A waiting change is then sent without asking.
- The order of categories, groups and accounts isn't checked. The last order sent stays.
- Statement imports are matched with what Actual has when they're sent, so they aren't checked either.

## Changes Tandem couldn't confirm

A transaction edit marked **Status unknown** was sent, but Tandem didn't get a final answer. Actual may already have it, so don't simply send it again.

1. Open it from Sync Center or the Budget card, and tap **Check status**.
2. Tandem asks Actual and shows what it found:
   - **Saved to Actual**: nothing more to do. Tap **Done**.
   - **Waiting to sync**: Actual didn't save it. It's still on this device and is sent on the next sync.
   - **Needs review** or **Rejected**: tap **Review** or **Review change**.
   - **Status not found**: Actual has no record of this edit. Leave it here, **Check again**, **Try again** or **Remove edit**.
   - **Status unknown**: Actual still couldn't confirm it. Check your budget in Actual, then **Try again** or **Remove edit**.
   - **Couldn't check this change**: the check failed. Tap **Check again**.

A budget change that was being sent when Tandem closed is looked at again after each sync. If this device had already saved it, it goes back to **Waiting to sync** and finishes with the saved result instead of being applied again. If the budget is downloaded again before that, so this device can no longer tell, it waits here for you instead. Entries are different: they are sent again automatically, under the same id. Any other stays here for you, since Actual may already have it: **Check Actual** looks the same way. When it can't tell, it says so. Check your budget, then choose **Check Actual** again, **Discard change**, or, if the change is missing, **Send again**. **Send again** only appears after such a check and goes away when you leave the page.

**Remove edit** asks first. It removes the edit from this device only. If Actual already saved it, removing it here doesn't undo it there.

Opening a waiting change from [Pending changes](#pending-changes) shows the same screen with **Waiting to sync** or **Syncing**.

## Rejected changes

A transaction edit marked **Rejected** didn't reach Actual, and Actual kept the previous value. A rejected **New transaction** was never added to Actual. The screen shows your edit's amount and **WHY IT WAS REJECTED**:

- The account no longer exists in Actual, or is closed.
- The payee or category no longer exists in Actual.
- The category is hidden in Actual.
- The edit touched part of a split that Actual manages through the full transaction. Update the full transaction in Actual. Earlier versions of Tandem sent this when you reconciled an account with a split in it. Remove those edits, then reconcile the account again.
- A part of a new split pays another account. Tandem can’t add a transfer inside a split, so choose another payee for that part, or add it in Actual.

A new transaction is saved on your device at once and sent in the background. If Actual turns it down while the app is still open, a notice stays until you close it; either way it is listed in Sync Center. For an expense, income or split, **Edit** opens it in the form again, and saving replaces the rejected entry and returns you to the page you reviewed it from. A template, a receipt that is read or something you share into that form makes it a new entry, and the rejected one stays.

Edit the transaction again with another account, payee or category. To drop the rejected edit, tap **Remove edit** and confirm. For a new transaction the button is **Remove transaction**, and removing it deletes the only copy.

A new transaction that an earlier version of Tandem rejected because you edited it before it synced also offers **Try again**. It puts the transaction back in your list and sends it. If you already added that transaction again by hand, tap **Remove transaction** instead, so it isn’t added twice.

## Budget changes

Budget changes, such as assigned amounts, moving money, categories, groups, accounts, payees and notes, have their own review screen. It shows the outcome, the change with the old and new amounts, and **WHAT HAPPENED** or **WHY IT WAS REJECTED**.

Tandem checks each budget change on this device before it reaches Actual. When one of those checks stops it, the screen says so and names the check, for example that the category the money was moving from didn't have that much available. Your budget is unchanged. When a payee, account, category, category group or schedule was merged or deleted in Actual, the screen says so.

An import with **Status unknown** says which account and dates to look at in Actual.

The buttons depend on what happened:

- **Use my change** and **Keep Actual's version**: another device changed the same thing later. See [When another device changed the same thing](#when-another-device-changed-the-same-thing).
- **Try again**: safe to send again, for example after an interrupted send.
- **Refresh budget**: Tandem needs the latest budget from Actual before it can tell what happened.
- **Check Actual**: Actual may already have the change. Tandem checks before doing anything, and finishes the change if this device already applied it. While the status is unknown, the screen names the change without before and after amounts, since the amounts may already include it.
- **Discard change**: removes it from this device. For a change with an unknown status, Tandem warns that Actual may already have saved it. For a change still waiting to sync, see [Discard a waiting budget change](#discard-a-waiting-budget-change).
- **Correct category name**: for a rejected category rename. Enter a new **Category name** and tap **Save correction**, or **Cancel correction**.

For an encrypted budget, unlock it first. Until then Tandem can't refresh or try again. **WHAT TO DO NEXT** appears when an assignment or reorder needs you to act in Budget or Actual.

None of these are offered while [read-only](security/app-lock.md#lock-editing-read-only-mode) is on.

### Discard a waiting budget change

A budget change that's **Waiting to sync** has **Discard change** on its review screen. Discarding takes it off this device before Actual gets it, so it can't be undone. The changes that depend on it go too, by the same rules as Undo:

- Discarding a new category group also discards the waiting changes made inside it: the categories added to it, and their budget amounts, rollover, names and other edits.
- Discarding a category delete also discards its waiting **Bring back category**.

The confirmation lists every change that will be discarded. Afterwards the budget figures, the Pending changes list and its counts update at once. When nothing is left, Pending changes says **All caught up.**, or **Nothing waiting to sync.** while the server can't be reached.

In a copy whose budget [is no longer on the server](#after-signing-in-again-or-when-a-budget-was-reset), a change can be discarded even after Tandem has tried to send it. The confirmation then says Actual may already have it.

Otherwise **Discard change** is turned off, with a note that says why, when Actual may already have the change: while it's **Syncing**, after Tandem has tried to send it, and while Tandem waits to refresh a change Actual already made. It's also off while another waiting change uses a category, group, payee or account the change adds, such as a waiting transaction in a new category, and while [read-only](security/app-lock.md#lock-editing-read-only-mode) is on.

**Discard change** and **Remove edit** are also refused, after you tap them, for a change this device already saved in the budget: it goes to Actual with the next sync, or is already there. The message says which. Undo it by making the opposite change. If this copy of the budget can no longer upload it, for example after a sync reset or a new password in Actual, use [Download again](sync-center.md) first.

A new category group can't be discarded while something outside it depends on it: a waiting transaction in one of its categories, money moved between one of its categories and a category outside the group, or a category moved into or out of it. Moving other groups around together with the new one keeps it too.

## Keep local changes safe

Do not clear app data, uninstall Tandem, or sign out while **Pending changes**
contains work that is pending, needs review, or has an unknown status. This
device must receive confirmation from Actual before a conflict is resolved. Wait
for the change to leave **Pending changes** before relying on it being saved in
Actual.

If Tandem closes while it's sending a change, the change keeps its place and is
sent by itself, once an encrypted budget is unlocked. This device records each
change it applies, so a change it already applied isn't applied again. If the
device's copy of the budget can't tell whether a budget change was applied, for
example after the budget was downloaded again, the change waits for you: tap
**Check Actual**.

If the budget was reset, replaced or deleted on the server before the change got
there, it stays in **Pending changes** in this device's saved copy, unsent. See
[After signing in again, or when a budget was reset](#after-signing-in-again-or-when-a-budget-was-reset).

For server-side trust and encrypted budgets, see [Architecture and trust](../concepts/architecture-and-trust.md).
For what Tandem sends to Actual, see [Actual compatibility](../concepts/actual-compatibility.md).
