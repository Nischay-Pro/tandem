# Apple Shortcuts

Tandem exposes its App Intents to the Shortcuts app, Siri, Spotlight, and the Action Button. Background intents run without opening Tandem. Foreground intents open Tandem directly to the target screen.

## App Intents Reference

| Intent                       | Runs in                                                             | Parameters (Type, Default)                                                                                                                                                                                                                                                                                      | Returns / Dialog                                                                                                                                                                                                                                                                              | Built-in Siri Phrases                                                                    |
| ---------------------------- | ------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------- |
| **Add transaction**          | Foreground                                                          | `Amount` (Number, optional), `Payee` (Text, optional)                                                                                                                                                                                                                                                           | Opens the New Transaction screen prefilled with amount and payee                                                                                                                                                                                                                              | _"Add a transaction in Tandem"_, _"Log a purchase in Tandem"_                            |
| **Log transaction**          | Background                                                          | `Amount` (Number, required), `Type` (`Money out` / `Money in`, default `Money out`), `Account` (Account, required), `Payee` (Payee, optional), `Category` (Category, optional), `Date` (Date, optional → today), `Notes` (Text, optional), `Cleared` (Boolean, default `false`), `External ID` (Text, optional) | Returns `transactionId` (Text) + spoken summary (or _"Already added, so nothing new was added."_)                                                                                                                                                                                             | _"Add expense in Tandem"_, _"Log an expense in Tandem"_, _"Log a transaction in Tandem"_ |
| **Transfer money**           | Background                                                          | `Amount` (Number, required), `From account` (Account, required), `To account` (Account, required), `Date` (Date, optional → today), `Notes` (Text, optional), `External ID` (Text, optional)                                                                                                                    | Returns `transactionId` (Text) + spoken summary                                                                                                                                                                                                                                               | _"Transfer money in Tandem"_, _"Move money between accounts in Tandem"_                  |
| **Mark transaction cleared** | Background                                                          | `Transaction ID` (Text, required, e.g. output from `Log transaction`)                                                                                                                                                                                                                                           | Spoken status (_"Marked cleared. It syncs to Actual next."_ or _"It’s already cleared."_)                                                                                                                                                                                                     | _(Use inside Shortcuts)_                                                                 |
| **Move money**               | Foreground                                                          | `Amount` (Number, optional), `From category` (Category, optional), `To category` (Category, optional)                                                                                                                                                                                                           | Opens the category with the Move money sheet prefilled, ready to confirm                                                                                                                                                                                                                      | _"Move money between categories in Tandem"_, _"Cover overspending in Tandem"_            |
| **Left to spend**            | Background (requires device unlock)                                 | `Category` (Category, required)                                                                                                                                                                                                                                                                                 | Returns remaining amount (Number) + spoken sentence + visual snippet card showing budgeted vs. spent                                                                                                                                                                                          | _"How much is left for [Category] in Tandem"_, _"How much is left to spend in Tandem"_   |
| **Account balance**          | Background (requires device unlock)                                 | `Account` (Account, required)                                                                                                                                                                                                                                                                                   | Returns balance (Number) + spoken sentence (includes unsynced edits on this device)                                                                                                                                                                                                           | _"What’s the balance of [Account] in Tandem"_, _"Account balance in Tandem"_             |
| **Ask Tandem**               | Background (requires device unlock, iOS 26 with Apple Intelligence) | `Question` (Text, required), `Budget` (Budget, optional)                                                                                                                                                                                                                                                        | Returns a short answer (Text) + spoken sentence: left, spent or budgeted for a category over a month, a year or recent months, a month against your average, the biggest spending categories, what’s or went over budget, an account balance, ready to assign, or bills due in the next month | _"Ask Tandem a question"_, _"Ask Tandem about my budget"_                                |
| **Open in Tandem**           | Foreground                                                          | `Screen` (`Scan receipt`, `Budget checkup`, `Accounts`, `Review transactions`)                                                                                                                                                                                                                                  | Opens the chosen screen in Tandem                                                                                                                                                                                                                                                             | _"Open [Screen] in Tandem"_, _"Show [Screen] in Tandem"_                                 |

> **Ask Tandem**: Apple’s on-device model only works out what you’re asking (which category or account, which period, how many months to average). The answer is read from the budget on this device, so your numbers and your budget’s names never reach the model, and the same read rules apply as for Left to spend.
>
> Try _“How much did I spend on travel this year?”_, _“Dining this month compared with my 6-month average”_, _“Which categories went over budget in the last 3 months?”_ or _“What were my biggest spending categories last month?”_. “The last 3 months” includes this month, and an average covers the months before the one you ask about. This month follows your **Month starts on** setting, so with a payday start it’s the month you’re in today. Months this device hasn’t synced yet are left out, and Tandem says so when none are there.

> **Choosing a budget**: **Log transaction**, **Transfer money**, **Mark transaction cleared**, **Left to spend** and **Account balance** take an optional **Budget**. Leave it empty for the budget open in Tandem, or pick any budget Tandem last listed on this device. Type account and category names for a budget that isn't open. Tandem matches them when the action runs, and changes to it sync the next time you open that budget.

> **Tip on encrypted budgets in Shortcuts**: When an encrypted budget is locked and has not enabled locked reads, entity pickers show no account or category names so nothing leaks. You can still type an account or category name manually. Tandem seals it and matches it when you next unlock the budget.

## Spotlight Indexing (iOS 18+)

On iOS 18 and later, Tandem indexes your open budget's **account, category, and payee names** in Spotlight so searching a category name offers **Left to spend** directly from Spotlight.

For privacy, Spotlight indexing is **automatically cleared and disabled** whenever:

- **Read balances** is turned off,
- **App lock** or **Hide budget amounts** is turned on, or
- the open budget is **end-to-end encrypted** (encrypted budget names are never sent to Spotlight).

## iOS 18 Controls, Quick Actions and Share Extension

- **Control Center, Lock Screen and Action Button (iOS 18+)**: Add Tandem's **Add transaction** or **Scan receipt** control to Control Center, the Lock Screen bottom corners, or the iPhone Action Button.
- **Home Screen Quick Actions**: Touch and hold the Tandem app icon to jump straight to **Add transaction**.
- **iOS Share Extension**: From Messages, Mail, or any banking app, tap **Share → Tandem** on a payment alert, receipt text, order confirmation, or PDF receipt. Tandem queues up to **100,000 characters** (kept for **1 hour** and automatically cleared after use) and opens the New Transaction screen prefilled using your [custom payment message formats](payment-messages.md) or built-in bank parsers.

## Apple Shortcuts Recipes

### Recipe 1: Auto-log Apple Pay / Wallet tap purchases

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

### Recipe 2: "How much is left for Groceries?" via Siri or Action Button

1. In Tandem, turn on **Read balances** in **Settings → Automation** (and ensure **App lock** and **Hide budget amounts** are off).
2. Either ask Siri directly: _"Hey Siri, how much is left for Groceries in Tandem?"_ (no setup required).
3. To bind it to the **Action Button** or a Home Screen icon, create a new Shortcut with **Left to spend** → pick `Groceries` (or leave it set to **Ask Each Time** so you can pick any category on the spot).

### Recipe 3: Monthly recurring bill transfer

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

## Tap to pay (Wallet automation)

Log every Apple Pay purchase with a personal Shortcuts automation, without opening Tandem. It works in every country and needs no special entitlement. **Tap to pay** is in **Settings → Automation** on iPhone and iPad. Tap **How to set it up** there for the same steps.

1. In Tandem, turn on **Add transactions** in **Settings → Automation**.
2. Under **Tap to pay**, tap **Link a card**. Enter the **Card name, as Wallet shows it**, choose the **Account** its payments go to, and tap **Save**.
3. In Shortcuts, open **Automation** and tap **New Automation**.
4. Choose **Wallet**, pick your cards and choose **Run Immediately**.
5. Add Tandem's **Log card payment** action and give it the **Amount**, **Merchant** and **Card** from the shortcut input.
6. Optionally turn on **Review before adding** to approve each payment first.

### Linked cards

Each linked card shows with its account. Card links belong to the budget open in Tandem, and payments go to that budget. Tandem matches the card name without regard to case or extra spaces. If the linked account has since closed, the row reads **Account no longer open**. Tap the card to pick another account. To stop logging a card, tap it, then **Unlink**. Tandem asks **Unlink this card?** first. **Link a card** is unavailable until the budget has an open account.

### What gets logged

Wallet amounts such as `$4.50`, `1.234,56 €` or `₹1,234` are read as money out: the last `.` or `,` is the decimal mark only when one or two digits follow it. The merchant becomes the payee, cleaned up and matched as for any automation, and Actual's rules run on sync. With **Review before adding** on, each payment waits under **To approve**.

If a payment can't be logged, Tandem posts a notification that opens it as a new transaction with the amount and merchant filled in, so nothing is lost. Common reasons:

- the card isn't linked: **Link this card to an account in Tandem under Settings → Automation → Tap to pay.**
- **Wallet didn't give an amount Tandem can read.**
- **Add transactions** is off, read-only is on, or no budget is open.
