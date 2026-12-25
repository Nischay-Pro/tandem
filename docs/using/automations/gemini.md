# Gemini and Google Assistant

![Automation settings, whose switches also govern Gemini and Google Assistant](../../images/screenshots/pages/page-automation-light.webp)

On Android, assistants reach Tandem through AppFunctions, App Actions, deep links, and a Quick Settings tile.

## Android 16+ AppFunctions (`TandemAppFunctionService`)

On **Android 16 and later**, Tandem registers `TandemAppFunctionService` so assistants like **Gemini** can log transactions, transfer money, check balances, and answer spending questions over several months directly, governed by the exact same **Settings → Automation** switches, lock checks, and Undo notifications as Tasker.

| Function               | Required Opt-in      | Parameters                                                                                                                                                                                                                                                                                             | Return Fields                                                                              |
| ---------------------- | -------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------ |
| `logTransaction`       | **Add transactions** | `amount` (decimal with `.`, e.g. `-12.40` or unsigned with `direction`), `direction` (`"out"` / `"in"`, optional), `account` (required), `payee` (optional), `category` (optional), `date` (`YYYY-MM-DD`, optional), `notes` (optional), `cleared` (Boolean, default `false`), `externalId` (optional) | `transactionId`, `summary` (empty when repeated), `repeated`                               |
| `transferMoney`        | **Add transactions** | `amount` (decimal with `.`, e.g. `250.00`), `fromAccount` (required), `toAccount` (required), `date` (`YYYY-MM-DD`, optional), `notes` (optional), `externalId` (optional)                                                                                                                             | `transactionId`, `summary`, `repeated`                                                     |
| `leftToSpend`          | **Read balances**    | `category` (required), `month` (`YYYY-MM`, optional → current month)                                                                                                                                                                                                                                   | `amount` (negative when overspent), `budgeted`, `spent`, `overspent` (Boolean), `sentence` |
| `accountBalance`       | **Read balances**    | `account` (required)                                                                                                                                                                                                                                                                                   | `balance` (negative when owed), `sentence`                                                 |
| `spendingSummary`      | **Read balances**    | `category` (optional → whole budget), `period` (optional → this month, see below)                                                                                                                                                                                                                      | `spent`, `budgeted`, `months` (months of the period on this device), `text`, `sentence`    |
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

`period` takes `this`, `last`, a month (`YYYY-MM`), `last-N` for the last N months including this one (2–24, such as `last-3`), `year` (this year so far), `last-year`, or a year (`YYYY`). This month is the one you're in today under your **Month starts on** setting, and `last` and `last-N` count back from it (see [Reports and insights](../features/settings.md#reports-and-insights)). `year` counts spending from the year's first month up to the month you're in, as **Year to date** does in Reports, so in January before the start day it's just the month still running from December. Its budgeted amounts come from Actual's months from January up to the current one. Budgeted amounts for this month come from Actual's current month, and `last-N` takes them from the N Actual months ending with it. Periods are read from the months synced to this device only. Nothing is fetched and no amounts leave Tandem except in the answer to the assistant that asked.

## Google Assistant App Actions (`actions.intent.OPEN_APP_FEATURE`)

On any Android version with Google Assistant, you can open Tandem directly to four core screens by voice:

| Feature Slug      | Example Voice Phrases                                                                                                              |
| ----------------- | ---------------------------------------------------------------------------------------------------------------------------------- |
| `add-transaction` | _"Open add transaction in Tandem"_, _"Open new transaction in Tandem"_, _"Add an expense in Tandem"_, _"Log a purchase in Tandem"_ |
| `scan-receipt`    | _"Scan a receipt in Tandem"_, _"Open receipt scanner in Tandem"_                                                                   |
| `budget-checkup`  | _"Open budget checkup in Tandem"_, _"Open budget health in Tandem"_                                                                |
| `accounts`        | _"Open accounts in Tandem"_, _"Open account balances in Tandem"_                                                                   |

## Deep Links (`app.tandemforactual://`) and Android Quick Settings Tile

Any launcher, NFC tag, widget, or automation tool on Android or iOS can open Tandem directly via URI:

| Deep Link                                        | Aliases                          | Destination                                                              |
| ------------------------------------------------ | -------------------------------- | ------------------------------------------------------------------------ |
| `app.tandemforactual://open/add-transaction`     | `transaction`, `new-transaction` | New Transaction screen (supports query parameters below)                 |
| `app.tandemforactual://open/scan-receipt`        | `receipt`                        | New Transaction screen with receipt camera open                          |
| `app.tandemforactual://open/budget-checkup`      | `checkup`                        | Budget Checkup screen                                                    |
| `app.tandemforactual://open/accounts`            | `account`                        | Accounts screen                                                          |
| `app.tandemforactual://open/review-transactions` | _(none)_                         | Review Transactions screen                                               |
| `app.tandemforactual://open/bill`                | _(none)_                         | Schedules with the bill `id` (a schedule ID) open, ready to post or skip |
| `app.tandemforactual://open/move-money`          | _(none)_                         | Move money sheet (`from`, `to` (category IDs) and `amount` prefill it)   |
| `app.tandemforactual://open/subscriptions`       | _(none)_                         | Subscriptions screen (subscription price-rise alerts open it)            |
| `app.tandemforactual://open/read-only`           | _(none)_                         | **Privacy and security**, where **Lock editing** turns read-only off     |
| `app.tandemforactual://open/receipt-photos`      | _(none)_                         | **Receipt photos** settings (receipt photo clean-up alerts open it)      |
| `app.tandemforactual://open/sync-center`         | _(none)_                         | Sync Center (sync, review and rejected-edit alerts open it)              |
| `app.tandemforactual://open/budget`              | _(none)_                         | Budget (overspending alerts open it)                                     |
| `app.tandemforactual://open/activity`            | _(none)_                         | Activity (large transaction alerts open it)                              |
| `app.tandemforactual://open/bank-connections`    | _(none)_                         | Bank connections (bank sync failure alerts open it)                      |
| `app.tandemforactual://open/change-history`      | _(none)_                         | Change history (changes from other devices open it)                      |

**Prefilling `add-transaction` via query parameters:**

```text title="Example deep link"
app.tandemforactual://open/add-transaction?amount=12.50&payee=Corner%20Cafe&account=<accountId>
```

- `amount`: plain decimal with a dot and no grouping (e.g. `12.50`). In a currency without decimals it's whole units, so `1500` is ¥1,500
- `payee`: URL-encoded payee name (e.g. `Corner%20Cafe`)
- `account`: the Actual account ID (opens the form with that account preselected)

**Android Quick Settings Tile**: Pull down Android Quick Settings, tap the edit pencil, and add Tandem's **Add transaction** tile (`QuickAddTileService`) for one-tap access from anywhere on the device.
