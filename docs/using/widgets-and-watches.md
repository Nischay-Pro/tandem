# Widgets, Wear OS, and Apple Watch

For anyone checking budget balances from their Home Screen, Lock Screen, cover display, or wrist, and logging quick expenses without opening the full app.

---

## Android Home Screen and cover widgets

Tandem includes **7 Home Screen widgets** on Android, plus cover-screen variants for foldable devices (such as Samsung Galaxy Z Flip cover screens) and a system **Quick Settings Tile**.

### Android widget catalog

| Widget                       | Sizes & surfaces                                                         | What it shows                                                                                                             |
| ---------------------------- | ------------------------------------------------------------------------ | ------------------------------------------------------------------------------------------------------------------------- |
| **Budget**                   | Small, Medium, Large + **Samsung Cover** (`Budget for the cover screen`) | Ready to assign (or Saved in Tracking mode), spent this month, and a quick-add button.                                    |
| **Left to spend** (Category) | Resizable + **Samsung Cover** (`Left to spend for the cover screen`)     | Remaining balance this month for the categories you pick, highlighting overspent categories.                              |
| **Net worth**                | Resizable                                                                | Total net worth across your open accounts, along with Assets and Debts totals.                                            |
| **Upcoming bills**           | Resizable                                                                | Scheduled bills due in the next two weeks, ordered soonest first. Tap a bill to open it in Tandem, ready to post or skip. |
| **Monthly spending**         | Resizable                                                                | This month’s total spending compared against last month, plus your top spending categories.                               |
| **Account balances**         | Resizable                                                                | Current balances of the specific accounts you choose during widget setup.                                                 |
| **Quick add**                | Compact button                                                           | One-tap shortcut to start a new transaction directly in a chosen account.                                                 |

### Android Quick Settings Tile and app shortcuts

- **Quick Settings Tile**: Pull down the Android notification shade, tap **Edit**, and add the **Add transaction** tile from Tandem to open a new transaction from anywhere — even over other apps.
- **Launcher app shortcuts**: Press and hold the Tandem app icon to jump straight to **Add transaction**, **Scan a receipt**, **Budget checkup**, or **Accounts**.

---

## iOS Home Screen, Lock Screen, and Control Center

Tandem includes **7 WidgetKit widgets** across the iPhone and iPad Home Screen and Lock Screen, plus **iOS 18 Control Center, Lock Screen, and Action Button controls**.

### iOS widget catalog

| Widget               | Supported families                                                     | What it shows                                                                                                                                                                |
| -------------------- | ---------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Left to spend**    | Home Screen (Small, Medium, Large) · Lock Screen (Rectangular, Inline) | Remaining balance this month in the categories you pick (touch and hold → **Edit Widget** to choose categories). Medium and Large include a `+` button to add a transaction. |
| **Ready to assign**  | Home Screen (Small, Medium) · Lock Screen (Rectangular, Inline)        | Ready to assign (or Saved in Tracking mode). Medium adds **Spent this month** and a `+` quick-add button.                                                                    |
| **Quick add**        | Home Screen (Small) · Lock Screen (Circular)                           | Starts a new transaction in one tap.                                                                                                                                         |
| **Net worth**        | Home Screen (Small, Medium) · Lock Screen (Rectangular, Inline)        | Open-account net worth total, with Assets and Debts breakdown on the Home Screen.                                                                                            |
| **Upcoming bills**   | Home Screen (Medium, Large)                                            | Scheduled payments due in the next two weeks (up to 4 in Medium, up to 9 in Large). Tap a bill to open it in Tandem, ready to post or skip.                                  |
| **Monthly spending** | Home Screen (Small, Medium, Large)                                     | This month’s spending compared against last month, plus your top spending categories.                                                                                        |
| **Account balances** | Home Screen (Small, Medium, Large)                                     | Configurable list of balances for the accounts you pick in **Edit Widget** (up to 3 in Small, 4 in Medium, 9 in Large).                                                      |

On iOS 17 and later, Home Screen widgets show an **eye** button next to their title. Tap it to hide amounts on all Tandem widgets (they show `••••`) and tap again to show them, without opening Tandem. It works alongside **Hide budget amounts** in the app, which always hides them.

### iOS 18 Control Center, Lock Screen, and Action Button controls

On iOS 18 and later, Tandem registers two native controls you can place in **Control Center**, swap onto the **Lock Screen** bottom buttons, or assign to the **Action Button**:

- **Add transaction**: Opens Tandem straight to a new transaction form.
- **Scan receipt**: Opens Tandem’s on-device receipt camera scanner for a new transaction.

---

## Wear OS app, Tiles, and Complications

![Wear OS showing Tandem glance, tile, upcoming bills, and quick add screens](../images/screenshots/wear-os-showcase.webp)

The Wear OS app connects to Tandem on your paired Android device. Nothing on the watch signs in to Actual or stores a full copy of your budget — the watch only receives lightweight summaries and sends quick-added transactions back to Tandem on your Android device. See [Install on a Wear OS watch](install-app.md#install-on-a-wear-os-watch) to install it.

### Glance view and Quick Add

- **Glance view**: Shows your headline **Left to spend** figure (either per day for the rest of the month or the month’s total), your next upcoming bill, and your pinned categories.
- **Quick Add (keypad & voice)**: Tap **Add** on the watch to log a new transaction in three quick steps:
  1. Enter the **amount** using the watch keypad or **voice input** (microphone button).
  2. Pick a **category**.
  3. Optionally pick a **recent payee** (or skip).

  The transaction is saved to the account you used last, queued through Tandem on your Android device, and tagged with the watch in Change History.

### Wear OS Tiles

Add Tandem Tiles to your watch carousel for instant swipe-over access:

- **Left to spend**: Displays your headline left-to-spend amount with a quick-add button.
- **Next bill**: Shows your next scheduled bill, due date, and amount.

### Wear OS Complications

Add Tandem Complications directly to your watch face:

- **Left to spend** (with category picker): Tracks either your overall budget left to spend or a single category you choose when configuring the complication.
- **To budget**: Displays how much money is waiting to be assigned.
- **Next bill**: Displays your next upcoming bill and when it is due.

---

## Apple Watch app, Complications, and Smart Stack

![Apple Watch showing Tandem glance, upcoming bills, and quick add screens](../images/screenshots/apple-watch-showcase.webp)

The Apple Watch app is bundled with the iOS app. After installing Tandem on iPhone, add it from the iPhone **Watch** app under **Available apps**. Just like Wear OS, the Apple Watch never stores your server credentials or full budget — it receives compact summaries from Tandem on iPhone.

### Glance view and Quick Add

- **Glance view**: Displays your headline **Left to spend** amount (per-day or monthly total), optional next bill, and pinned categories, plus a dedicated bills page.
- **Quick Add**: Enter an amount, choose a category, and optionally pick a recent payee. Tandem on iPhone records the transaction to your last-used account and marks it from the watch in Change History.

### Apple Watch Complications and Smart Stack

| Complication      | Supported families                                           | Behavior                                                                                                                                                                                             |
| ----------------- | ------------------------------------------------------------ | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Left to spend** | Circular, Rectangular, Inline, Corner                        | Shows your budget headline (per-day or monthly total) and automatically respects Apple Watch always-on display privacy redaction.                                                                    |
| **Category**      | Circular (capacity gauge), Rectangular (linear capacity bar) | Tracks one pinned category you choose, filling as the category is spent and turning red if overspent.                                                                                                |
| **To budget**     | Rectangular                                                  | Shows money waiting to be assigned along with when the summary was last synced.                                                                                                                      |
| **Next bill**     | Rectangular                                                  | Shows your next bill, due date, and amount. On the day a bill is due, it automatically raises its **Smart Stack** relevance so it surfaces near the top of your Smart Stack for the rest of the day. |

---

## Watch settings and privacy

Configure how your watch behaves in Tandem under **Settings → Watch**:

- **Quick add from the watch**: Turn quick-adding transactions from the watch on or off.
- **Send summary only after unlock**: When **Biometric unlock** is enabled, the watch receives fresh numbers only after you unlock Tandem on your main device and shows **Locked** until then. Turn this off if you want background syncs to update the watch automatically. _(Encrypted budgets always wait until you unlock them.)_
- **Lead with an amount a day**: Shows what is left split across the remaining days of the month first (for example, `$93 a day`). Turn this off to lead with the month’s total instead.
- **Next bill on the glance**: Shows the next upcoming bill directly under your left-to-spend headline in addition to the bills page.
- **Categories on the glance**: Lists your pinned categories under the headline. Turning this off keeps the glance minimal while complications can still follow individual categories.
- **Pinned categories**: Pick up to **6 categories** in the exact order you want them on the watch. If you do not pick any, the watch shows your first 6 categories.

### How privacy mode and encrypted budgets affect widgets and watches

Tandem protects your financial figures consistently across every widget and watch surface:

- **Hide budget amounts**: When **Hide budget amounts** is turned on in **Settings → Security and privacy**, Home Screen widgets, Lock Screen widgets, and watch surfaces automatically hide amounts and display a prompt to open Tandem instead. Chosen categories and accounts stay remembered so you do not have to reconfigure widgets when you turn amounts back on.
- **Encrypted budgets**:
  - **Android**: Widgets and background updates can refresh an encrypted budget only while **Schedule background sync** holds the background sync key on this device (or after you unlock the budget in Tandem). Watch quick-adds wait until you unlock the encrypted budget in Tandem.
  - **iOS**: Widgets and watch summaries respect your **Read while locked** / unlock state — while an encrypted budget is locked, widgets show **Locked. Open Tandem to unlock it.** and watch quick-adds apply once you unlock the budget in Tandem.

---

## Related guides

- [Install the app (including Wear OS and Apple Watch)](install-app.md)
- [Privacy, security, and server connectivity](security-and-connectivity.md)
- [Complete feature guide](features-overview.md)
- [Automations (Tasker, Shortcuts, and assistants)](automations.md)
