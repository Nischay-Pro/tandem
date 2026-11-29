# Use Tandem offline and review conflicts

For people using Tandem on a phone or tablet. The local budget works offline
after it has synced successfully on this device once.

## What happens when you save

Tandem saves supported changes on this device first. When Actual is reachable,
Tandem sends the change directly to your Actual server and waits for Actual to
confirm it. The change stays in **Pending Changes** while Tandem waits for
confirmation. If the connection drops after you send an edit, it may already
have reached Actual. Check its status before trying again.

```mermaid
flowchart TD
  save[Save edit in Tandem] --> outbox["Local-first outbox<br/>Pending Changes"]
  outbox --> ready{"Can Tandem reach Actual?"}
  ready -->|Offline| outbox
  ready -->|Online| send[Direct sync to Actual]
  send -->|Confirmed| synced[Synced]
  send -->|Edits conflict| review[Needs review]
  review -->|Choose version & sync| resolved[Resolved & synced]
  send -->|Edit refused| rejected[Rejected]
  send -->|Outcome unconfirmed| unknown[Status unknown]
  unknown --> check[Check status before trying again]
```

Tandem tries again when you sync, return to the app, or the connection returns.
The device may defer background work, so use **Sync now** when you need it to
try now. See [sync status names](sync-status.md) for the labels shown in the
app.

## What works without a connection

| Area                                            | Works offline                                                                                                            | Needs a connection                                                            |
| ----------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------ | ----------------------------------------------------------------------------- |
| Budget, accounts, activity, search, and reports | Read the budget and transactions saved on this device.                                                                   | First sign-in, opening a budget never synced here, or refreshing from Actual. |
| Transactions                                    | Add, edit, and delete locally. New transactions can use a payee or account that is still waiting to sync.                | Actual must confirm the change before Tandem marks it synced.                 |
| Payees, categories, and budget plan             | Queue supported payee, category, group, and assigned-amount changes.                                                     | Actual must confirm queued changes before other devices see them.             |
| Accounts                                        | Queue supported account creation, rename, close, reopen, and order changes.                                              | Actual must confirm the change.                                               |
| Schedules                                       | View saved schedules; create new schedules and queue edits, deletes, posts, and skips.                                   | Actual must confirm queued actions.                                           |
| Statement import                                | Parse CSV, TSV, OFX, QFX, and QIF files on-device, match duplicates against the local budget copy, and queue the import. | Actual must confirm the queued import before other devices see it.            |
| Bank sync and budget discovery                  | Keep using a previously synced budget.                                                                                   | Sign-in, finding budgets, and bank sync through Actual.                       |
| Encrypted budgets                               | Read and unlock a previously synced encrypted budget offline on both Android and iOS.                                    | Reaching Actual to exchange new sync messages.                                |

The local copy belongs to the server and Actual account used to sign in. A
different account cannot use it. For details about what Actual and this device
can read, see [data and privacy](../concepts/architecture-and-trust.md).
Both Android and iOS can optionally save the budget password with biometric
protection and support optional background sync for encrypted budgets.

## Review a conflict

Actual may have changed or deleted a transaction while this device had another
edit waiting. Tandem keeps the local edit and marks it **Needs review** so you
can compare it with Actual.

1. Open **Pending Changes** and select the item marked **Needs review**.
2. Compare the versions and choose one of the actions shown on the screen.
3. Keep Tandem open until Actual confirms the choice.

**Check:** the item leaves the review list only after Actual confirms the
resolution through direct sync. If the device goes offline, the choice cannot be
completed; reconnect and try again. If the status is unknown, check the edit
status before trying again or removing the edit. See
[sync status names](sync-status.md).

## Keep local changes safe

Do not clear app data, uninstall Tandem, or sign out while **Pending Changes**
contains work that is pending, needs review, or has an unknown status. This
device must receive confirmation from Actual before a conflict is resolved. Wait
for **Synced** before relying on the change being saved in Actual.

For server-side trust and encrypted budgets, see [Architecture and trust](../concepts/architecture-and-trust.md).
For what Tandem sends to Actual, see [Actual compatibility](../concepts/actual-compatibility.md).
