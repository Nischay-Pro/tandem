# Automations (Apple Shortcuts, Android Tasker, Gemini & Google Assistant)

Tandem supports hands-free transaction logging, balance lookups, and budget alerts through **Apple Shortcuts and Siri** on iOS and iPadOS, a native **Tasker plugin** on Android, **Gemini / Android 16+ AppFunctions**, **Google Assistant App Actions**, **deep links**, and **custom payment message formats** for shared bank alerts.

Everything runs on this device against your local copy of the open budget and syncs directly to your Actual Budget server.

---

## 1. Security Gates & How Automation Works

![Tandem Automation, Bank Connections, Security & Privacy, and Export & Backup screens](../images/screenshots/features/automations-banking-security-light.webp)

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

---

## 2. Apple Shortcuts & Siri (iOS & iPadOS)

Tandem exposes its App Intents to the Shortcuts app, Siri, Spotlight, and the Action Button. Background intents run without opening Tandem; foreground intents open Tandem directly to the target screen.

### App Intents Reference

| Intent                       | Runs in                                                             | Parameters (Type, Default)                                                                                                                                                                                                                                                                                      | Returns / Dialog                                                                                                                                                                                                                                                                      | Built-in Siri Phrases                                                                    |
| ---------------------------- | ------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------- |
| **Add transaction**          | Foreground                                                          | `Amount` (Number, optional), `Payee` (Text, optional)                                                                                                                                                                                                                                                           | Opens the New Transaction screen prefilled with amount and payee                                                                                                                                                                                                                      | _"Add a transaction in Tandem"_, _"Log a purchase in Tandem"_                            |
| **Log transaction**          | Background                                                          | `Amount` (Number, required), `Type` (`Money out` / `Money in`, default `Money out`), `Account` (Account, required), `Payee` (Payee, optional), `Category` (Category, optional), `Date` (Date, optional → today), `Notes` (Text, optional), `Cleared` (Boolean, default `false`), `External ID` (Text, optional) | Returns `transactionId` (Text) + spoken summary (or _"Already added, so nothing new was added."_)                                                                                                                                                                                     | _"Add expense in Tandem"_, _"Log an expense in Tandem"_, _"Log a transaction in Tandem"_ |
| **Transfer money**           | Background                                                          | `Amount` (Number, required), `From account` (Account, required), `To account` (Account, required), `Date` (Date, optional → today), `Notes` (Text, optional), `External ID` (Text, optional)                                                                                                                    | Returns `transactionId` (Text) + spoken summary                                                                                                                                                                                                                                       | _"Transfer money in Tandem"_, _"Move money between accounts in Tandem"_                  |
| **Mark transaction cleared** | Background                                                          | `Transaction ID` (Text, required — e.g. output from `Log transaction`)                                                                                                                                                                                                                                          | Spoken status (_"Marked cleared. It syncs to Actual next."_ or _"It’s already cleared."_)                                                                                                                                                                                             | _(Use inside Shortcuts)_                                                                 |
| **Move money**               | Foreground                                                          | `Amount` (Number, optional), `From category` (Category, optional), `To category` (Category, optional)                                                                                                                                                                                                           | Opens the category with the Move money sheet prefilled, ready to confirm                                                                                                                                                                                                              | _"Move money between categories in Tandem"_, _"Cover overspending in Tandem"_            |
| **Left to spend**            | Background (requires device unlock)                                 | `Category` (Category, required)                                                                                                                                                                                                                                                                                 | Returns remaining amount (Number) + spoken sentence + visual snippet card showing budgeted vs. spent                                                                                                                                                                                  | _"How much is left for [Category] in Tandem"_, _"How much is left to spend in Tandem"_   |
| **Account balance**          | Background (requires device unlock)                                 | `Account` (Account, required)                                                                                                                                                                                                                                                                                   | Returns balance (Number) + spoken sentence (includes unsynced edits on this device)                                                                                                                                                                                                   | _"What’s the balance of [Account] in Tandem"_, _"Account balance in Tandem"_             |
| **Ask Tandem**               | Background (requires device unlock, iOS 26 with Apple Intelligence) | `Question` (Text, required), `Budget` (Budget, optional)                                                                                                                                                                                                                                                        | Returns a short answer (Text) + spoken sentence: left, spent or budgeted for a category over a month, a year or recent months, a month against your average, the biggest spending categories, what’s or went over budget, an account balance, ready to assign, or bills due this week | _"Ask Tandem a question"_, _"Ask Tandem about my budget"_                                |
| **Open in Tandem**           | Foreground                                                          | `Screen` (`Scan receipt`, `Budget checkup`, `Accounts`, `Review transactions`)                                                                                                                                                                                                                                  | Opens the chosen screen in Tandem                                                                                                                                                                                                                                                     | _"Open [Screen] in Tandem"_, _"Show [Screen] in Tandem"_                                 |

> **Ask Tandem**: Apple’s on-device model only works out what you’re asking (which category or account, which period, how many months to average). The answer is read from the budget on this device, so your numbers and your budget’s names never reach the model, and the same read rules apply as for Left to spend.
>
> Try _“How much did I spend on travel this year?”_, _“Dining this month compared with my 6-month average”_, _“Which categories went over budget in the last 3 months?”_ or _“What were my biggest spending categories last month?”_. “The last 3 months” includes this month; an average covers the months before the one you ask about. Months this device hasn’t synced yet are left out, and Tandem says so when none are there.

> **Choosing a budget**: **Log transaction**, **Transfer money**, **Mark transaction cleared**, **Left to spend** and **Account balance** take an optional **Budget**. Leave it empty for the budget open in Tandem, or pick any budget Tandem last listed on this device. Type account and category names for a budget that isn't open; Tandem matches them when the action runs, and changes to it sync the next time you open that budget.

> **Tip on encrypted budgets in Shortcuts**: When an encrypted budget is locked and has not enabled locked reads, entity pickers show no account or category names so nothing leaks. You can still type an account or category name manually — Tandem seals it and matches it when you next unlock the budget.

### Spotlight Indexing (iOS 18+)

On iOS 18 and later, Tandem indexes your open budget's **account, category, and payee names** in Spotlight so searching a category name offers **Left to spend** directly from Spotlight.

For privacy, Spotlight indexing is **automatically cleared and disabled** whenever:

- **Read balances** is turned off,
- **App lock** or **Hide budget amounts** is turned on, or
- the open budget is **end-to-end encrypted** (encrypted budget names are never sent to Spotlight).

### iOS 18 Controls, Quick Actions & Share Extension

- **Control Center, Lock Screen & Action Button (iOS 18+)**: Add Tandem's **Add transaction** or **Scan receipt** control to Control Center, the Lock Screen bottom corners, or the iPhone Action Button.
- **Home Screen Quick Actions**: Touch and hold the Tandem app icon to jump straight to **Add transaction**.
- **iOS Share Extension**: From Messages, Mail, or any banking app, tap **Share → Tandem** on a payment alert, receipt text, order confirmation, or PDF receipt. Tandem queues up to **100,000 characters** (kept for **1 hour** and automatically cleared after use) and opens the New Transaction screen prefilled using your [custom payment message formats](#5-custom-payment-message-formats-share-sheet-and-bank-alerts) or built-in bank parsers.

### Apple Shortcuts Recipes

#### Recipe 1: Auto-log Apple Pay / Wallet tap purchases

Automatically record every Apple Pay purchase the moment you tap your device.

1. In Tandem, go to **Settings → Automation** and turn on **Add transactions**.
2. Open Apple **Shortcuts** → **Automation** tab → **+** → **Transaction**.
3. Choose the card(s) you want to track (or leave **Any Card**), select **Run Immediately**, and tap **Next**.
4. Tap **New Blank Automation** → **Add Action** → search for **Tandem** → select **Log transaction**.
5. Configure the parameters:
   - **Type**: `Money out`
   - **Amount**: Tap the field and choose the **Shortcut Input → Amount** variable.
   - **Account**: Pick the matching Actual account (e.g. `Apple Card` or `Everyday Credit`).
   - **Payee**: Choose **Shortcut Input → Merchant**.
   - **External ID**: Combine **Shortcut Input → Card or Pass** + `-` + **Shortcut Input → Amount** + `-` + **Current Date** (formatted `yyyyMMddHHmm`) so accidental re-triggers within the same minute do not duplicate.
6. Tap **Done**. Every Apple Pay tap now logs in the background, runs Actual's rules on sync, and sends an Undo notification.

#### Recipe 2: "How much is left for Groceries?" via Siri or Action Button

1. In Tandem, turn on **Read balances** in **Settings → Automation** (and ensure **App lock** and **Hide budget amounts** are off).
2. Either ask Siri directly: _"Hey Siri, how much is left for Groceries in Tandem?"_ — no setup required.
3. To bind it to the **Action Button** or a Home Screen icon, create a new Shortcut with **Left to spend** → pick `Groceries` (or leave it set to **Ask Each Time** so you can pick any category on the spot).

#### Recipe 3: Monthly recurring bill transfer

1. Create a new **Personal Automation** in Shortcuts → **Time of Day** → **Monthly** (e.g. 1st of the month at 8:00 AM) → **Run Immediately**.
2. Add **Format Date** on **Current Date** with custom format `yyyy-MM` (we will use this for the repeat-check ID).
3. Add Tandem's **Transfer money** action:
   - **Amount**: `1500`
   - **From account**: `Checking`
   - **To account**: `Rent & Bills`
   - **Notes**: `Monthly rent transfer`
   - **External ID**: `rent-transfer-[Formatted Date]` (e.g. `rent-transfer-2026-11`).
4. Because `External ID` is unique per month, running the shortcut twice in the same month will never create a duplicate transfer.

---

### Tap to pay (Wallet automation)

Log every Apple Pay purchase without opening Tandem, worldwide and without any special entitlement:

1. In Tandem, go to **Settings → Automation → Tap to pay** and **Link a card**: type the card's name as Wallet shows it and pick the budget account its payments go to.
2. In Shortcuts, open **Automation → New Automation → Wallet**, pick your cards and choose **Run Immediately**.
3. Add Tandem's **Log card payment** action and pass it the **Amount**, **Merchant** and **Card** from the shortcut input.

Wallet amounts such as `$4.50`, `1.234,56 €` or `₹1,234` are read as money out. Merchant text is cleaned up and Actual's rules run as for any automation. With **Review before adding** on, each payment waits under **To approve**. If a payment can't be logged (an unlinked card, an unreadable amount, a locked budget), Tandem posts a notification that opens it as a new transaction, so nothing is lost.

## 3. Android Tasker Plugin (Native Integration)

Tandem includes a native Tasker plugin with **2 Actions**, **3 Events**, and **1 State**. In Tasker, choose **Plugin → Tandem** and pick the action, event, or state you need.

Saving a Tandem action, event, or state gives the automation app its own key; only Tasker, MacroDroid, Automate, and Locale get one. **Settings → Automation → Apps with access** lists the apps holding a key, and removing one stops everything that app saved until you save it again. While app lock is on, Tandem's setup screens ask you to unlock first.

> **Tip on unset Tasker variables**: If you pass an unset Tasker variable (such as `%payee` when a regex didn't match), Tandem treats it as blank instead of writing the literal text `"%payee"`. Errors return in Tasker's `%err` (numeric error code `1`–`16`, or `99` for an unexpected error) and `%errmsg` (human-readable message) without crashing your task.

### Tasker Actions

#### Action: `Add transaction`

Requires **Add transactions** enabled in **Settings → Automation**.

| Input field   | Required? | Format & Notes                                                                                                                                                                                               |
| ------------- | --------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `amount`      | Yes       | Must start with `-` for money out or `+` for money in, formatted for your budget (e.g. `-12.40` or `+250.00`). If `transfer_to` is set and the sign is omitted, Tandem treats it as money leaving `account`. |
| `account`     | Yes       | Existing open account name (case-insensitive) or account ID.                                                                                                                                                 |
| `payee`       | No        | Existing payee name/ID or new payee name (boilerplate is cleaned; raw text kept in `imported_payee`). Ignored when `transfer_to` is set.                                                                     |
| `category`    | No        | Existing category name/ID. Unknown categories leave the transaction uncategorized. Ignored for off-budget accounts and transfers.                                                                            |
| `date`        | No        | `YYYY-MM-DD` (e.g. `2026-11-27`). Defaults to today.                                                                                                                                                         |
| `notes`       | No        | Free-form transaction notes.                                                                                                                                                                                 |
| `cleared`     | No        | `true`, `yes`, `1`, `on` (cleared) or `false`, `no`, `0`, `off` (default: uncleared).                                                                                                                        |
| `external_id` | No        | Repeat-check ID. Duplicates within 30 days are ignored and return the original ID.                                                                                                                           |
| `transfer_to` | No        | Destination open account name/ID. Turns the entry into a transfer between `account` and `transfer_to`.                                                                                                       |

| Output variable          | Value                                                                                                             |
| ------------------------ | ----------------------------------------------------------------------------------------------------------------- |
| `%tandem_transaction_id` | The new transaction's ID in Tandem (or the original transaction ID if `external_id` was repeated within 30 days). |

#### Action: `Read budget`

Requires **Read balances** enabled in **Settings → Automation** (and **App lock** / **Hide budget amounts** off). Reads this device's local budget copy only — no network request is made.

| Input field | Required? | Format & Notes                                                                                         |
| ----------- | --------- | ------------------------------------------------------------------------------------------------------ |
| `category`  | No        | Category name or ID. When omitted, left-to-spend, budgeted, and spent reflect the entire budget month. |
| `account`   | No        | Account name or ID. When provided, populates `%tandem_account_balance`.                                |
| `month`     | No        | `YYYY-MM` (e.g. `2026-11`). Defaults to the current month.                                             |

| Output variable           | Value (plain decimal with `.` and no grouping, e.g. `-12.40` or `42.10`)                          |
| ------------------------- | ------------------------------------------------------------------------------------------------- |
| `%tandem_left_to_spend`   | Remaining amount in the chosen category (or whole month). Negative when overspent.                |
| `%tandem_budgeted`        | Amount budgeted for the category (or whole month).                                                |
| `%tandem_spent`           | Amount spent (positive number; refunds reduce it).                                                |
| `%tandem_account_balance` | Balance of the chosen `account`, including unsynced local edits (blank if `account` was omitted). |
| `%tandem_to_budget`       | Ready to assign amount for the month.                                                             |

### Tasker Events & State

Budget events are evaluated **after background sync**. To protect your financial data from other apps listening to Android broadcasts, Tandem's wake-up broadcast carries **only an opaque event ID** — never category names, schedule names, or amounts. Tasker's plugin runner then reads the details directly from Tandem's database only if **Read balances** is enabled (events are retained for 1 hour, up to 50 recent events).

| Type      | Plugin Name            | Optional Filter                      | Output Variables                                                                          | Privacy Behavior                                                                                                                                      |
| --------- | ---------------------- | ------------------------------------ | ----------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Event** | `Category overspent`   | `category` (name or ID; blank = any) | `%tandem_category`, `%tandem_overspent_by`                                                | Fires once per newly overspent category after sync. Blocked if **App lock** or **Hide budget amounts** is on.                                         |
| **Event** | `Schedule due today`   | _(none)_                             | `%tandem_schedule_name`, `%tandem_amount`, `%tandem_due_date`                             | Fires once per schedule due today after sync. Blocked if **App lock** or **Hide budget amounts** is on.                                               |
| **Event** | `Sync failed`          | _(none)_                             | `%tandem_error`                                                                           | Fires once per run of failures until a sync succeeds again. **Fires even when App lock or Hide budget amounts is on** (needs only **Read balances**). |
| **State** | `Category over budget` | `category` (name or ID; blank = any) | `%tandem_category` (comma-separated if multiple), `%tandem_overspent_by` (combined total) | Active whenever the category (or any category) is overspent this month. Inactive while reads are closed.                                              |

### Android Tasker Recipes

#### Recipe 1: Auto-log bank SMS / push notifications with AutoNotification

1. In Tandem, go to **Settings → Automation** and turn on **Add transactions**.
2. In Tasker, create a new **Profile** → **Event** → **Plugin → AutoNotification → Intercept**:
   - **Apps**: Select your bank or wallet app (e.g. Google Wallet, Chase, Monzo).
   - **Text Filter**: e.g. `spent` or `paid` (match your bank's alert phrasing).
3. In the linked **Task**:
   - **Action 1 — Variable Search Replace**:
     - Variable: `%antext`
     - Search: `(?i)(?:spent|paid)\s+\$?([0-9]+(?:\.[0-9]{1,2})?)\s+at\s+([^.]+)`
     - Store Matches In: `%match` (or use **Simple Match/Regex** with named groups `(?<amt>...)` and `(?<merchant>...)`).
   - **Action 2 — Plugin → Tandem → Add transaction**:
     - **Amount**: `-%amt`
     - **Account**: `Everyday Checking`
     - **Payee**: `%merchant`
     - **Notes**: `%antext`
     - **External ID**: `%ankey` (AutoNotification's unique notification key — prevents duplicate entries if the notification updates).
4. Optional: Enable **Continue Task After Error** on Action 2 and add an **If `%err` Is Set** → **Notify** `"Tandem couldn't log transaction: %errmsg"` so you know if an account name or amount failed.

#### Recipe 2: Overspent category alert (notification, webhook, or smart light)

1. In Tandem, turn on **Read balances** in **Settings → Automation** and turn on **Sync in the background** in **Settings → Sync preferences**.
2. In Tasker, create a **Profile** → **Event** → **Plugin → Tandem → Category overspent**.
   - Leave **Category** blank to watch all categories, or enter `Dining Out` to watch one.
3. In the linked **Task**:
   - **Alert → Notify**: Title `Over budget: %tandem_category`, Text `Overspent by %tandem_overspent_by this month.`
   - _(Optional)_ Add an **HTTP Request** action to post a webhook to Home Assistant, Slack, or Discord, or flash a smart bulb red.

#### Recipe 3: Morning budget briefing

1. Create a **Profile** → **Time** → `08:00` (repeat daily).
2. In the linked **Task**:
   - **Action 1 — Plugin → Tandem → Read budget**:
     - **Category**: `Groceries`
     - **Account**: `Checking`
     - Leave **Month** blank for the current month.
   - **Action 2 — Alert → Notify** (or **Say**):
     - Title: `Morning Budget Briefing`
     - Text: `Groceries left: %tandem_left_to_spend · Checking: %tandem_account_balance · Ready to assign: %tandem_to_budget`

---

## 4. Gemini & Google Assistant (Android)

### Android 16+ AppFunctions (`TandemAppFunctionService`)

On **Android 16 and later**, Tandem registers `TandemAppFunctionService` so assistants like **Gemini** can log transactions, transfer money, check balances, and answer spending questions over several months directly — governed by the exact same **Settings → Automation** switches, lock checks, and Undo notifications as Tasker.

| Function               | Required Opt-in      | Parameters                                                                                                                                                                                                                                                                                             | Return Fields                                                                              |
| ---------------------- | -------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------ |
| `logTransaction`       | **Add transactions** | `amount` (decimal with `.`, e.g. `-12.40` or unsigned with `direction`), `direction` (`"out"` / `"in"`, optional), `account` (required), `payee` (optional), `category` (optional), `date` (`YYYY-MM-DD`, optional), `notes` (optional), `cleared` (Boolean, default `false`), `externalId` (optional) | `transactionId`, `summary` (empty when repeated), `repeated`                               |
| `transferMoney`        | **Add transactions** | `amount` (decimal with `.`, e.g. `250.00`), `fromAccount` (required), `toAccount` (required), `date` (`YYYY-MM-DD`, optional), `notes` (optional), `externalId` (optional)                                                                                                                             | `transactionId`, `summary`, `repeated`                                                     |
| `leftToSpend`          | **Read balances**    | `category` (required), `month` (`YYYY-MM`, optional → current month)                                                                                                                                                                                                                                   | `amount` (negative when overspent), `budgeted`, `spent`, `overspent` (Boolean), `sentence` |
| `accountBalance`       | **Read balances**    | `account` (required)                                                                                                                                                                                                                                                                                   | `balance` (negative when owed), `sentence`                                                 |
| `spendingSummary`      | **Read balances**    | `category` (optional → whole budget), `period` (optional → this month; see below)                                                                                                                                                                                                                      | `spent`, `budgeted`, `months` (months of the period on this device), `text`, `sentence`    |
| `compareWithAverage`   | **Read balances**    | `category` (optional → whole budget), `month` (`this`, `last` or `YYYY-MM`, optional → this month), `months` (1–24, optional → 3)                                                                                                                                                                      | `spent`, `average`, `difference` (negative when less), `months`, `text`, `sentence`        |
| `topCategories`        | **Read balances**    | `period` (optional → this month), `limit` (1–10, optional → 3)                                                                                                                                                                                                                                         | `categories` (`name`, `spent`), `text`, `sentence`                                         |
| `overBudgetCategories` | **Read balances**    | `period` (optional → this month)                                                                                                                                                                                                                                                                       | `categories` (`name`, `months` over budget), `text`, `sentence` (names only, no amounts)   |

**Example prompts for Gemini (Android 16+):**

- _"Log a $14.50 expense at Corner Café in Checking under Coffee in Tandem."_
- _"Transfer $250 from Checking to Savings in Tandem."_
- _"How much do I have left to spend in Groceries in Tandem?"_
- _"What’s my Checking balance in Tandem?"_
- _"How much did I spend on travel this year in Tandem?"_
- _"How does my dining this month compare with my 3-month average in Tandem?"_
- _"Which categories went over budget in the last 3 months in Tandem?"_

`period` takes `this`, `last`, a month (`YYYY-MM`), `last-N` for the last N months including this one (2–24, such as `last-3`), `year` (this year so far), `last-year`, or a year (`YYYY`). Periods are read from the months synced to this device only; nothing is fetched and no amounts leave Tandem except in the answer to the assistant that asked.

### Google Assistant App Actions (`actions.intent.OPEN_APP_FEATURE`)

On any Android version with Google Assistant, you can open Tandem directly to four core screens by voice:

| Feature Slug      | Example Voice Phrases                                                                                                              |
| ----------------- | ---------------------------------------------------------------------------------------------------------------------------------- |
| `add-transaction` | _"Open add transaction in Tandem"_, _"Open new transaction in Tandem"_, _"Add an expense in Tandem"_, _"Log a purchase in Tandem"_ |
| `scan-receipt`    | _"Scan a receipt in Tandem"_, _"Open receipt scanner in Tandem"_                                                                   |
| `budget-checkup`  | _"Open budget checkup in Tandem"_, _"Open budget health in Tandem"_                                                                |
| `accounts`        | _"Open accounts in Tandem"_, _"Open account balances in Tandem"_                                                                   |

### Deep Links (`app.tandemforactual://`) & Android Quick Settings Tile

Any launcher, NFC tag, widget, or automation tool on Android or iOS can open Tandem directly via URI:

| Deep Link                                        | Aliases                          | Destination                                                                   |
| ------------------------------------------------ | -------------------------------- | ----------------------------------------------------------------------------- |
| `app.tandemforactual://open/add-transaction`     | `transaction`, `new-transaction` | New Transaction screen (supports query parameters below)                      |
| `app.tandemforactual://open/scan-receipt`        | `receipt`                        | New Transaction screen with receipt camera open                               |
| `app.tandemforactual://open/budget-checkup`      | `checkup`                        | Budget Checkup screen                                                         |
| `app.tandemforactual://open/accounts`            | `account`                        | Accounts screen                                                               |
| `app.tandemforactual://open/review-transactions` | _(none)_                         | Review Transactions screen                                                    |
| `app.tandemforactual://open/bill`                | _(none)_                         | Upcoming bills with the bill `id` (a schedule ID) open, ready to post or skip |
| `app.tandemforactual://open/move-money`          | _(none)_                         | Move money sheet; `from`, `to` (category IDs) and `amount` prefill it         |

**Prefilling `add-transaction` via query parameters:**

```text
app.tandemforactual://open/add-transaction?amount=12.50&payee=Corner%20Cafe&account=<accountId>
```

- `amount`: plain decimal with a dot and no grouping (e.g. `12.50`)
- `payee`: URL-encoded payee name (e.g. `Corner%20Cafe`)
- `account`: the Actual account ID (opens the form with that account preselected)

**Android Quick Settings Tile**: Pull down Android Quick Settings, tap the edit pencil, and add Tandem's **Add transaction** tile (`QuickAddTileService`) for one-tap access from anywhere on the device.

---

## 5. Custom Payment Message Formats (Share Sheet and Bank Alerts)

When you share a bank SMS, email snippet, or payment alert into Tandem (via the Android Share sheet or the iOS Share Extension), Tandem extracts the amount, direction, payee, account, date, and reference automatically.

If your bank uses an unusual message layout, teach Tandem by example in **Settings → Automation → Payment message formats → Add a format**. Custom formats are **evaluated before Tandem's built-in bank parsers**.

1. Paste one real payment message from your bank. Tandem spots the amount and date for you.
2. Tap a label (**Amount**, **Payee**, **Account**, **Date**, **Reference**, or **In or out**), then tap the words in the message it covers. Tap the next word to extend a mark, or a marked word to clear it.
3. Check the live **Reads:** line, then tap **Save**.

Tandem writes the pattern for you. Numbers you didn't mark, such as a balance, match any number, so the next message from the same bank still reads. To write the regular expression yourself, turn on **Write the pattern yourself**; formats you wrote by hand open that way.

On iPhone and iPad with Apple Intelligence (iOS 26), a message no format recognises is read by Apple's on-device model before Tandem's general rules. The message never leaves the device, and Tandem only accepts the model's amount when those digits appear in the message itself.

> Custom payment message formats are stored as Tandem planning records, so if you run [Tandem Extension Sync](tandem-extension.md), they sync across your devices automatically.

### Writing the pattern yourself

The named groups below are what each label becomes.

Patterns run case-insensitively (`RegexOption.IGNORE_CASE`).

| Named Group     | Required? | Purpose                                                                                   |
| --------------- | --------- | ----------------------------------------------------------------------------------------- |
| `(?<amount>…)`  | **Yes**   | The transaction amount (e.g. `12.40` or `1,250.00`).                                      |
| `(?<type>…)`    | No        | Direction keyword (e.g. `debited`, `spent`, `paid` vs. `credited`, `received`, `refund`). |
| `(?<payee>…)`   | No        | Merchant or counterparty name.                                                            |
| `(?<account>…)` | No        | Account label or last-4 digits used to match an account.                                  |
| `(?<date>…)`    | No        | Transaction date from the alert.                                                          |
| `(?<ref>…)`     | No        | Bank reference or authorization code (saved for deduplication/notes).                     |

### Working Example

**Sample bank alert:**

```text
Alert: $42.85 debited from Checking-4821 at Trader Joe's on 2026-11-27. Ref: TXN994182
```

**Pattern:**

```regex
\$(?<amount>[0-9,]+\.\d{2})\s+(?<type>debited|credited)\s+(?:from|to)\s+(?<account>[A-Za-z0-9-]+)\s+at\s+(?<payee>.+?)\s+on\s+(?<date>\d{4}-\d{2}-\d{2})\.\s+Ref:\s+(?<ref>\S+)
```

Turn on **Write the pattern yourself**, paste the sample into the message field and the pattern into **Pattern**, and check the live **Reads:** line before tapping **Save**. Marking the same parts on the sample gives an equivalent pattern without writing one.

---

## 6. Encrypted Budgets & the Sealed Automation Inbox

End-to-end encrypted Actual budgets keep their password out of memory while locked. Tandem handles automated writes and reads carefully so your budget stays private even when automations fire in the background.

### Automated Writes While Locked (Sealed Automation Inbox)

When you unlock an encrypted budget, Tandem generates a **P-256 key pair** for that budget:

- The **private key** stays strictly inside the budget's encrypted vault.
- The **public key** is saved on this device in the clear so background automations can seal new entries without needing the budget password.

When an automation adds a transaction or transfer while the encrypted budget is locked:

1. Tandem validates the basic fields (amount sign, account, date, cleared flag).
2. It encrypts the payload using a fresh ephemeral **P-256 ECDH** key + **HKDF-SHA256** + **AES-256-GCM** (authenticated against the entry header and budget ID) and appends it to a local, backup-excluded inbox file.
3. The caller receives _"Saved. It will be added when you next open Tandem."_ and Tandem posts a **generic notification with Undo** that shows no amount, payee, or account.
4. The next time you open and unlock the budget in Tandem, Tandem decrypts the sealed entries in order, skips any that were withdrawn via Undo, runs payee matching and the 30-day `externalId` check, adds them to the outbox, and syncs them to Actual (where Actual's rules run).

```mermaid
sequenceDiagram
    participant Caller as Shortcuts / Tasker / Gemini
    participant Inbox as Local Sealed Inbox (No-Backup)
    participant User as User (Notification / App)
    participant Vault as Encrypted Budget Vault
    participant Actual as Actual Budget Server

    Caller->>Inbox: Log transaction while budget is locked
    Note over Inbox: Generate ephemeral P-256 key<br/>ECDH + HKDF-SHA256 + AES-256-GCM<br/>using budget's public key
    Inbox-->>Caller: "Saved. It will be added when you next open Tandem."
    Inbox->>User: Generic notification ("Transaction saved") + Undo

    alt User taps Undo before unlock
        User->>Inbox: Append withdrawal marker (x entry_id)
        Note over Inbox: Entry skipped on unlock
    else User opens & unlocks budget in Tandem
        User->>Vault: Unlock with budget password
        Vault->>Inbox: Read & decrypt sealed entries with vault private key
        Vault->>Vault: Payee matching, 30-day externalId check & outbox enqueue
        Vault->>Actual: Sync transactions (Actual rules run on server)
        Vault->>Inbox: Empty processed inbox file
    end
```

For cryptographic details and the exact binary format, see [Sealed automation inbox](../develop/sealed-inbox.md).

### Automated Reads for Encrypted Budgets

Background reads cannot prompt for your budget password, so reading balances or firing budget events while an encrypted budget is locked requires storing the unlock key in protected device storage:

- **Android**: Turn on **Schedule background sync** for that encrypted budget so Tandem keeps its background sync key in Android protected storage. Without it, reads fail with `BUDGET_LOCKED (4)`.
- **iOS**: Enable allowing widgets, Siri, and Shortcuts to read the encrypted budget while locked. Without it, reads fail with `BUDGET_LOCKED (4)` and ask you to open Tandem. (Spotlight indexing is always disabled for encrypted budgets regardless of this setting.)

---

## 7. Automation Error Codes Reference (`1`–`16`)

Tasker receives these numeric codes in `%err` (along with the message in `%errmsg`). Shortcuts and AppFunctions surface the corresponding message directly.

| Code | Name             | Cause                                                                                                                                                  | How to fix                                                                                                                        |
| ---- | ---------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------ | --------------------------------------------------------------------------------------------------------------------------------- |
| `1`  | `WRITES_OFF`     | **Add transactions** is turned off.                                                                                                                    | Turn on **Add transactions** in **Settings → Automation**.                                                                        |
| `2`  | `READS_OFF`      | **Read balances** is turned off.                                                                                                                       | Turn on **Read balances** in **Settings → Automation**.                                                                           |
| `3`  | `NO_BUDGET`      | No budget is currently selected in Tandem.                                                                                                             | Open Tandem and open a budget first.                                                                                              |
| `4`  | `BUDGET_LOCKED`  | The open encrypted budget is locked and cannot be opened in the background.                                                                            | On Android, turn on **Schedule background sync** for this budget; on iOS, allow locked reads or open Tandem to unlock the budget. |
| `5`  | `READ_ONLY`      | **Lock editing** (read-only mode) is turned on.                                                                                                        | Turn off **Lock editing** in **Settings → Security and privacy**.                                                                 |
| `6`  | `AMOUNT`         | Amount is missing, zero, unsigned (when required), disagrees with `direction`, exceeds the max limit, or has more decimals than the budget's currency. | Start the amount with `-` (outflow) or `+` (inflow), e.g. `-12.40`, and match your currency's decimal places.                     |
| `7`  | `ACCOUNT`        | Account is missing, not found, closed, identical to the destination account in a transfer, or the destination transfer payee is not synced yet.        | Use an existing open account name or ID; for transfers, choose two different accounts and sync once first.                        |
| `8`  | `DATE`           | Date is not valid `YYYY-MM-DD` or is too far in the future.                                                                                            | Format the date as `YYYY-MM-DD` (e.g. `2026-11-27`) within the next few years, or leave it blank for today.                       |
| `9`  | `PAYEE`          | Payee refers to an account's transfer payee in a regular transaction.                                                                                  | Use `transfer_to` / **Transfer money** for transfers between accounts, and a regular payee for normal transactions.               |
| `10` | `CLEARED`        | Invalid `cleared` value, or **Mark transaction cleared** was called on a transaction that is unsynced, reconciled, or part of a split.                 | Use `true`/`false`/`yes`/`no`/`1`/`0`/`on`/`off`; open Tandem directly to clear unsynced, reconciled, or split transactions.      |
| `11` | `MONTH`          | Month is not valid `YYYY-MM`.                                                                                                                          | Format the month as `YYYY-MM` (e.g. `2026-11`), or leave it blank for the current month.                                          |
| `12` | `CATEGORY`       | Requested category name or ID does not exist in the open budget (for reads).                                                                           | Check the spelling of the category name or pass its category ID.                                                                  |
| `13` | `NOT_ON_DEVICE`  | The requested budget month or transaction ID is not in this device's local database.                                                                   | Open Tandem and sync so the month or transaction is downloaded to this device.                                                    |
| `14` | `SAVE_FAILED`    | Tandem could not save the transaction to the local database.                                                                                           | Open Tandem and try again.                                                                                                        |
| `15` | `APP_LOCKED`     | **App lock** (biometric lock) is turned on, which blocks all automation reads.                                                                         | Turn off **App lock** in **Settings → Security and privacy** if you want automations to read balances.                            |
| `16` | `AMOUNTS_HIDDEN` | **Hide budget amounts** (privacy mode) is turned on, which blocks all automation reads.                                                                | Turn off **Hide budget amounts** in Tandem to allow automations to read balances.                                                 |

_(Unexpected internal failures in Tasker return code `99`.)_
