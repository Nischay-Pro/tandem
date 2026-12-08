# Automations

Tandem supports hands-free transaction logging, balance lookups, and budget alerts through **Apple Shortcuts and Siri** on iOS and iPadOS, a native **Tasker plugin** on Android, **Gemini / Android 16+ AppFunctions**, **Google Assistant App Actions**, **deep links**, and **custom payment message formats** for shared bank alerts.

Everything runs on this device against your local copy of the open budget and syncs directly to your Actual Budget server.

## Security gates

![Tandem Automation, Bank Connections, Security & Privacy, and Export & Backup screens](../../images/screenshots/features/automations-banking-security-light.webp)

Before any automation app or assistant can touch your budget, turn on the access you want in **Settings → Automation**. Both switches start **off**.

| Setting (`Settings → Automation`) | Preference key            | What it allows                                                                                                                                                                                     | Blocked when…                                                                                         |
| --------------------------------- | ------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------- |
| **Add transactions**              | `automationWritesEnabled` | Adding transactions, transfers, and marking transactions cleared. Nothing can be edited or deleted.                                                                                                | **Lock editing** (read-only mode in **Settings → Security and privacy**) is on, or no budget is open. |
| **Read balances**                 | `automationReadsEnabled`  | Reading category left-to-spend, budgeted, spent (for a month, a year or recent months), ready to assign, account balances, and budget events. Never exposes transaction history, payees, or notes. | **App lock** (biometric lock) or **Hide budget amounts** (privacy mode) is on, or no budget is open.  |

### Core Safeguards & Behaviors

- **30-day deduplication (`externalId` / `external_id`)**: Pass a stable repeat-check ID (such as an Apple Pay card/timestamp key, SMS notification key, or bank reference). If Tandem receives the same ID again within **30 days**, it adds nothing and returns the original `transactionId` with `repeated = true`.
- **Undo notifications on every write**: Every automated transaction or transfer posts a local notification with a one-tap **Undo** action.
  - If the transaction has not synced yet (or is waiting in the sealed inbox), **Undo** removes it immediately with no sync needed.
  - If it already synced to Actual, **Undo** queues a deletion for the next sync.
  - On Android, the notification uses private lock-screen visibility (`VISIBILITY_PRIVATE`) showing only _"Transaction added — Unlock to see the details."_ on a locked screen, and both platforms respect **Hide budget amounts**.
- **Review before adding**: With **Review before adding** on (under **Add transactions**, off by default), each transaction an automation app or assistant adds waits under **To approve** on its account. Approve it to let it into the register, open it to edit first, or reject it to delete it. The notification reads _"To approve …"_ instead of _"Added …"_. On iOS that notification also has an **Approve** button, so you can let it in without opening Tandem.
- **Payee matching & Actual rules**: Tandem checks for an exact payee ID or name match first. If none matches, it strips common card-processor boilerplate (such as `SQ *` or terminal suffixes), tries matching again, and preserves the raw text as `imported_payee` so your Actual Budget server rules still run on sync.
  - **Unknown account**: fails with an error (must match an existing open account).
  - **Unknown category**: succeeds and leaves the transaction uncategorized.
  - **Unknown payee**: succeeds and creates the payee when it syncs.
  - **Transfers**: leave payee and category empty; Actual automatically creates the matching transaction in the destination account.
- **Change History**: Every automated write records the source app (`Shortcuts`, `Tasker`, or `Assistant`) in Tandem's Change History.
- **Automatic background sync**: After every unsealed automated write, Tandem schedules a background sync so the transaction reaches Actual without opening the app.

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
    W2 -- "Yes" --> S1["Seal with budget P-256 public key<br/>into local Sealed Inbox"]
    S1 --> S2["Generic notification with Undo<br/>(no amount, payee, or account)"]
    S2 --> S3["Decrypt, run rules & sync<br/>on next budget unlock"]

    W2 -- "No / Unencrypted" --> D1{"Same externalId<br/>within 30 days?"}
    D1 -- "Yes" --> D2["Return original transactionId<br/>(repeated = true)"]
    D1 -- "No" --> D3["Match account, payee & category<br/>and enqueue to Local Outbox"]
    D3 --> D4["Post Undo notification<br/>& schedule Background Sync"]
```

## Set up

- [Apple Shortcuts](apple-shortcuts.md): Siri, Spotlight, controls, and the Share Extension on iPhone and iPad.
- [Tasker](tasker.md): the native Tasker plugin on Android.
- [Gemini & Google Assistant](gemini.md): AppFunctions, App Actions, deep links, and the Quick Settings tile.
- [Payment messages](payment-messages.md): teach Tandem your bank's alert format.
- [Encrypted budgets](encrypted-budgets.md): automations while an encrypted budget is locked.
- [Error codes](error-codes.md): what each automation error means and how to fix it.
