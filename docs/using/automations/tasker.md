# Tasker

![Automation settings with Add transactions, Read balances, Set up in Tasker and Apps with access](../../images/screenshots/pages/page-automation-light.webp)

Tandem includes a native Tasker plugin with **2 Actions**, **3 Events**, and **1 State**. In Tasker, choose **Plugin → Tandem** and pick the action, event, or state you need.

Saving a Tandem action, event, or state gives the automation app its own key. Only Tasker, MacroDroid, Automate, and Locale get one. **Settings → Automation → Apps with access** lists the apps holding a key, and removing one stops everything that app saved until you save it again. While app lock is on, Tandem's setup screens ask you to unlock first.

> **Tip on unset Tasker variables**: If you pass an unset Tasker variable (such as `%payee` when a regex didn't match), Tandem treats it as blank instead of writing the literal text `"%payee"`. Errors return in Tasker's `%err` (numeric error code `1`–`16`, or `99` for an unexpected error) and `%errmsg` (human-readable message) without crashing your task.

## Tasker Actions

### Action: `Add transaction`

Requires **Add transactions** enabled in **Settings → Automation**.

| Input field   | Required? | Format and Notes                                                                                                                                                                                             |
| ------------- | --------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `amount`      | Yes       | Must start with `-` for money out or `+` for money in, formatted for your budget (e.g. `-12.40` or `+250.00`). If `transfer_to` is set and the sign is omitted, Tandem treats it as money leaving `account`. |
| `account`     | Yes       | Existing open account name (case-insensitive) or account ID.                                                                                                                                                 |
| `payee`       | No        | Existing payee name/ID or new payee name (boilerplate is cleaned, raw text kept in `imported_payee`). Ignored when `transfer_to` is set.                                                                     |
| `category`    | No        | Existing category name/ID. Unknown categories leave the transaction uncategorized. Ignored for off-budget accounts and transfers.                                                                            |
| `date`        | No        | `YYYY-MM-DD` (e.g. `2026-11-27`). Defaults to today.                                                                                                                                                         |
| `notes`       | No        | Free-form transaction notes.                                                                                                                                                                                 |
| `cleared`     | No        | `true`, `yes`, `1`, `on` (cleared) or `false`, `no`, `0`, `off` (default: uncleared).                                                                                                                        |
| `external_id` | No        | Repeat-check ID. Duplicates within 30 days are ignored and return the original ID.                                                                                                                           |
| `transfer_to` | No        | Destination open account name/ID. Turns the entry into a transfer between `account` and `transfer_to`.                                                                                                       |

| Output variable          | Value                                                                                                             |
| ------------------------ | ----------------------------------------------------------------------------------------------------------------- |
| `%tandem_transaction_id` | The new transaction's ID in Tandem (or the original transaction ID if `external_id` was repeated within 30 days). |

### Action: `Read budget`

Requires **Read balances** enabled in **Settings → Automation** (and **App lock** / **Hide budget amounts** off). Reads this device's local budget copy only, with no network request made.

| Input field | Required? | Format and Notes                                                                                       |
| ----------- | --------- | ------------------------------------------------------------------------------------------------------ |
| `category`  | No        | Category name or ID. When omitted, left-to-spend, budgeted, and spent reflect the entire budget month. |
| `account`   | No        | Account name or ID. When provided, populates `%tandem_account_balance`.                                |
| `month`     | No        | `YYYY-MM` (e.g. `2026-11`). Defaults to the current month.                                             |

| Output variable           | Value (plain decimal with `.` and no grouping, e.g. `-12.40` or `42.10`)                          |
| ------------------------- | ------------------------------------------------------------------------------------------------- |
| `%tandem_left_to_spend`   | Remaining amount in the chosen category (or whole month). Negative when overspent.                |
| `%tandem_budgeted`        | Amount budgeted for the category (or whole month).                                                |
| `%tandem_spent`           | Amount spent (positive number, refunds reduce it).                                                |
| `%tandem_account_balance` | Balance of the chosen `account`, including unsynced local edits (blank if `account` was omitted). |
| `%tandem_to_budget`       | Ready to assign amount for the month.                                                             |

## Tasker Events and State

Budget events are evaluated **after background sync**. To protect your financial data from other apps listening to Android broadcasts, Tandem's wake-up broadcast carries **only an opaque event ID**, never category names, schedule names, or amounts. Tasker's plugin runner then reads the details directly from Tandem's database only if **Read balances** is enabled (events are retained for 1 hour, up to 50 recent events).

| Type      | Plugin Name            | Optional Filter                      | Output Variables                                                                          | Privacy Behavior                                                                                                                                      |
| --------- | ---------------------- | ------------------------------------ | ----------------------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Event** | `Category overspent`   | `category` (name or ID, blank = any) | `%tandem_category`, `%tandem_overspent_by`                                                | Fires once per newly overspent category after sync. Blocked if **App lock** or **Hide budget amounts** is on.                                         |
| **Event** | `Schedule due today`   | _(none)_                             | `%tandem_schedule_name`, `%tandem_amount`, `%tandem_due_date`                             | Fires once per schedule due today after sync. Blocked if **App lock** or **Hide budget amounts** is on.                                               |
| **Event** | `Sync failed`          | _(none)_                             | `%tandem_error`                                                                           | Fires once per run of failures until a sync succeeds again. **Fires even when App lock or Hide budget amounts is on** (needs only **Read balances**). |
| **State** | `Category over budget` | `category` (name or ID, blank = any) | `%tandem_category` (comma-separated if multiple), `%tandem_overspent_by` (combined total) | Active whenever the category (or any category) is overspent this month. Inactive while reads are closed.                                              |

## Android Tasker Recipes

### Recipe 1: Auto-log bank SMS / push notifications with AutoNotification

1. In Tandem, go to **Settings → Automation** and turn on **Add transactions**.
2. In Tasker, create a new **Profile** → **Event** → **Plugin → AutoNotification → Intercept**:
   - **Apps**: Select your bank or wallet app (e.g. Google Wallet, Chase, Monzo).
   - **Text Filter**: e.g. `spent` or `paid` (match your bank's alert phrasing).
3. In the linked **Task**:
   - **Action 1: Variable Search Replace**:
     - Variable: `%antext`
     - Search: `(?i)(?:spent|paid)\s+\$?([0-9]+(?:\.[0-9]{1,2})?)\s+at\s+([^.]+)`
     - Store Matches In: `%match` (or use **Simple Match/Regex** with named groups `(?<amt>...)` and `(?<merchant>...)`).
   - **Action 2: Plugin → Tandem → Add transaction**:
     - **Amount**: `-%amt`
     - **Account**: `Everyday Checking`
     - **Payee**: `%merchant`
     - **Notes**: `%antext`
     - **External ID**: `%ankey` (AutoNotification's unique notification key, which prevents duplicate entries if the notification updates).
4. Optional: Enable **Continue Task After Error** on Action 2 and add an **If `%err` Is Set** → **Notify** `"Tandem couldn't log transaction: %errmsg"` so you know if an account name or amount failed.

### Recipe 2: Overspent category alert (notification, webhook, or smart light)

1. In Tandem, turn on **Read balances** in **Settings → Automation** and turn on **Schedule background sync** in **Settings → Sync preferences**.
2. In Tasker, create a **Profile** → **Event** → **Plugin → Tandem → Category overspent**.
   - Leave **Category** blank to watch all categories, or enter `Dining Out` to watch one.
3. In the linked **Task**:
   - **Alert → Notify**: Title `Over budget: %tandem_category`, Text `Overspent by %tandem_overspent_by this month.`
   - _(Optional)_ Add an **HTTP Request** action to post a webhook to Home Assistant, Slack, or Discord, or flash a smart bulb red.

### Recipe 3: Morning budget briefing

1. Create a **Profile** → **Time** → `08:00` (repeat daily).
2. In the linked **Task**:
   - **Action 1: Plugin → Tandem → Read budget**:
     - **Category**: `Groceries`
     - **Account**: `Checking`
     - Leave **Month** blank for the current month.
   - **Action 2: Alert → Notify** (or **Say**):
     - Title: `Morning Budget Briefing`
     - Text: `Groceries left: %tandem_left_to_spend · Checking: %tandem_account_balance · Ready to assign: %tandem_to_budget`
