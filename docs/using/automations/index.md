# Automations

Tandem supports hands-free transaction logging, balance lookups and budget alerts through **Apple Shortcuts and Siri** on iOS and iPadOS, a native **Tasker plugin** on Android, **Gemini / Android 16+ AppFunctions**, **Google Assistant App Actions**, **deep links**, **custom payment message formats** for shared bank alerts, and opt-in [payment notifications](payment-messages.md#read-payment-notifications-android) on Android.

Everything runs on this device against your local copy of the open budget and syncs directly to your Actual Budget server.

## Security gates

![Tandem Automation, Bank Connections, Privacy and Security, and Export and Backup screens](../../images/screenshots/features/automations-banking-security-light.webp)

Before any automation app or assistant can touch your budget, turn on the access you want in **Settings → Automation**. The page opens by naming who can use it on this device: Shortcuts and Siri on iOS, Tasker and any other automation app on Android, and assistants too from Android 16. Both switches start **off**.

### Add transactions

**Add transactions** (**Log new transactions from other apps**) lets apps add transactions and transfers and mark transactions cleared. Nothing can be edited or deleted. It's refused while **Lock editing** (read-only mode in **Settings → Privacy and security**) is on, or when no budget is open.

**Review before adding** sits under it and only works while **Add transactions** is on. It's off by default. When on, added transactions wait under **To approve** on their account until you approve them.

### Read balances

**Read balances** (**Share left to spend and balances**) lets apps read category left to spend, budgeted and spent (for a month, a year or recent months), ready to assign, account balances and budget events. What was spent is counted the way Home counts it, following [What counts in totals](../features/settings.md#what-counts-in-totals). It never shares transactions, payees or notes. It's refused while **Biometric unlock** (app lock) or **Hide budget amounts** (privacy mode) is on, or when no budget is open.

### When a switch can't be used

The switch descriptions change to say why the open budget can't be reached:

- **Not available with sample data**: both switches are greyed out for the sample budget. Automation works with your own budgets only.
- **Encrypted budget: reads need Schedule background sync** (Android): turn on **Schedule background sync** for the encrypted budget so automation apps can read it while it's locked. Transactions added while it's locked are sealed and wait until you next unlock it. See [Encrypted budgets](encrypted-budgets.md).
- **Encrypted budget: reads need Read while locked** (iOS): turn on **Read while locked** for the encrypted budget so Shortcuts and Siri can read it while it's locked. Transactions added while it's locked are sealed and wait until you next unlock it. See [Encrypted budgets](encrypted-budgets.md).

### What apps can add and see

Tap **What apps can add and see** for a summary:

- **Add transactions**: amount, payee, category, account, date, notes and cleared state. Actual's rules run on each one, a notification offers **Undo**, Change history names the app, and nothing can be changed or deleted.
- **Read balances**: left to spend, budgeted, spent and ready to assign (for the budget or one category), each account's balance, and (after background sync) a category over budget, a schedule due today or a failed sync. No transactions, payees or notes, and nothing while app lock or **Hide budget amounts** is on.
- **Encrypted budgets**: transactions added while the budget is locked wait, sealed, until you next unlock it. Reads work only while **Schedule background sync** keeps the password on this device (Android) or with **Read while locked** on (iOS).

### Set up in Tasker or Shortcuts

Tap **Set up in Tasker** (Android) or **Set up in Shortcuts** (iOS) for the steps:

- **Tasker**: in Tasker, add a Plugin action, event or state, then choose Tandem and what it should do. Actions add a transaction or read the budget. Events fire when a category goes over budget, a schedule is due or a sync fails. See [Tasker](tasker.md).
- **Shortcuts**: open the Shortcuts app and make a new shortcut, search for Tandem and add its actions. Siri can run any shortcut you make by its name. See [Apple Shortcuts](apple-shortcuts.md).

### Apps with access

On Android, saving a Tandem action, event or state gives that automation app its own key. Only Tasker, MacroDroid, Automate and Locale get one. **Apps with access** lists every app holding a key, or says **No automation app has saved a Tandem action, event or state yet.**

To revoke one, tap the app, then **Remove access**. Everything that app saved from Tandem stops working until you save it again in that app.

### Core Safeguards and Behaviors

- **30-day repeat check (`externalId` / `external_id`)**: pass a stable repeat-check ID, such as an Apple Pay card and time, an SMS notification key or a bank reference. If Tandem receives the same ID again within **30 days**, it adds nothing and returns the original `transactionId` with `repeated = true`.
- **Undo notifications on every write**: every automated transaction or transfer posts a notification with a one-tap **Undo** action. On Android these use the **Added by automation apps** notification channel.
  - If the transaction hasn't synced yet, or is waiting sealed for a locked encrypted budget, **Undo** removes it immediately.
  - If it already synced to Actual, **Undo** queues a deletion for the next sync.
  - If it changed after it was added, Tandem asks you to open the app to remove it.
  - On Android, a locked screen shows only **Transaction added** and **Unlock to see the details.** Both platforms respect **Hide budget amounts**.
- **Review before adding**: with **Review before adding** on, each transaction an automation app or assistant adds gets `#unreviewed` at the end of its notes and waits under [To approve](../features/accounts.md#to-approve) on its account. Approve it to take the tag off, open it to edit first, or reject it to delete it. The notification reads _"To approve …"_ instead of _"Added …"_. On iOS that notification also has an **Approve** button, so you can let it in without opening Tandem.
- **Payee matching and Actual rules**: Tandem checks for an exact payee ID or name match first. If none matches, it strips card-processor tags and bank detail from the text, tries matching again, and keeps the original text as the imported payee so your Actual rules still see it on sync.
  - **Unknown account**: fails with an error (it must match an existing open account).
  - **Unknown category**: succeeds and leaves the transaction uncategorized.
  - **Unknown payee**: succeeds and creates the payee when it syncs.
  - **Transfers**: leave payee and category empty — Actual automatically creates the matching transaction in the destination account.
- **Change history**: every automated write records the source app (`Shortcuts`, `Tasker` or `Assistant`) in Tandem's Change history.
- **Automatic background sync**: after every automated write that isn't sealed, Tandem schedules a background sync so the transaction reaches Actual without opening the app.

### Automation Decision Pipeline

```mermaid
flowchart TD
    A["Automation Call<br/>(Shortcuts / Siri / Tasker / Gemini)"] --> B{"Opt-in enabled in<br/>Settings → Automation?"}
    B -- "No" --> E1["Fail: WRITES_OFF (1)<br/>or READS_OFF (2)"]
    B -- "Yes" --> C{"Write or Read?"}

    C -- "Read" --> R1{"App lock or<br/>Hide budget amounts on?"}
    R1 -- "Yes" --> E2["Fail: APP_LOCKED (15)<br/>or AMOUNTS_HIDDEN (16)"]
    R1 -- "No" --> R2{"Encrypted budget<br/>readable while locked?"}
    R2 -- "No" --> E3["Fail: BUDGET_LOCKED (4)"]
    R2 -- "Yes / Unencrypted" --> R3["Read local budget copy<br/>& return numbers"]

    C -- "Write" --> W1{"Lock editing<br/>(read-only mode) on?"}
    W1 -- "Yes" --> E4["Fail: READ_ONLY (5)"]
    W1 -- "No" --> W2{"Encrypted budget<br/>locked?"}
    W2 -- "Yes" --> S1["Seal with the budget's public key<br/>into the local sealed inbox"]
    S1 --> S2["Generic notification with Undo<br/>(no amount, payee, or account)"]
    S2 --> S3["Decrypt, run rules & sync<br/>on next budget unlock"]

    W2 -- "No / Unencrypted" --> D1{"Same externalId<br/>within 30 days?"}
    D1 -- "Yes" --> D2["Return original transactionId<br/>(repeated = true)"]
    D1 -- "No" --> D3["Match account, payee & category<br/>and save to the local outbox"]
    D3 --> D4["Post Undo notification<br/>& schedule background sync"]
```

## Set up

- [Apple Shortcuts](apple-shortcuts.md): Siri, Spotlight, controls, the Share Extension and tap to pay on iPhone and iPad.
- [Tasker](tasker.md): the native Tasker plugin on Android.
- [Gemini and Google Assistant](gemini.md): AppFunctions, App Actions, deep links and the Quick Settings tile.
- [Payment messages](payment-messages.md): teach Tandem your bank's alert format under **Payment message formats**.
- [Encrypted budgets](encrypted-budgets.md): automations while an encrypted budget is locked.
- [Error codes](error-codes.md): what each automation error means and how to fix it.
