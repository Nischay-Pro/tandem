# iOS widgets

![Tandem's iOS widgets with demo amounts in every Home Screen size: Left to spend, Ready to assign, Net worth, Quick add, Upcoming schedules, Monthly spending and Account balances, plus the Lock Screen inline, rectangular and circular widgets](../../images/screenshots/pages/page-widgets-ios-light.webp)

Tandem includes **7 WidgetKit widgets** across the iPhone and iPad Home Screen and Lock Screen, plus **iOS 18 Control Center, Lock Screen, and Action Button controls**.

## iOS widget catalog

| Widget                 | Supported families                                                     | What it shows                                                                                                                                                                                         |
| ---------------------- | ---------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **Left to spend**      | Home Screen (Small, Medium, Large) · Lock Screen (Rectangular, Inline) | Remaining balance this month in the categories you pick (touch and hold → **Edit Widget** to choose categories). Medium and Large include a `+` button to add a transaction.                          |
| **Ready to assign**    | Home Screen (Small, Medium) · Lock Screen (Rectangular, Inline)        | Ready to assign (or Saved in Tracking mode). Medium adds **Spent this month** and a `+` quick-add button.                                                                                             |
| **Quick add**          | Home Screen (Small) · Lock Screen (Circular)                           | Starts a new transaction in one tap.                                                                                                                                                                  |
| **Net worth**          | Home Screen (Small, Medium) · Lock Screen (Rectangular, Inline)        | Open-account net worth total, with Assets and Debts breakdown on the Home Screen, where it also names any currency left out for want of a rate. In Small, that note takes the place of the breakdown. |
| **Upcoming schedules** | Home Screen (Medium, Large)                                            | Scheduled payments due in the next month (up to 4 in Medium, up to 9 in Large). Tap a bill to open it in Tandem, ready to post or skip.                                                               |
| **Monthly spending**   | Home Screen (Small, Medium, Large)                                     | This month’s spending compared against last month through the same day, plus your top spending categories.                                                                                            |
| **Account balances**   | Home Screen (Small, Medium, Large)                                     | Configurable list of balances for the accounts you pick in **Edit Widget** (usually 2 in Small, up to 4 in Medium and 9 in Large).                                                                    |

Names and titles wrap onto more lines rather than being cut short. When a long name needs the room, a list widget shows fewer rows, and when not even one row fits, it shows how many there are instead. Large amounts shrink a little to stay on one line. In Small, **Left to spend** and **Account balances** put each amount under its name, so they usually show two rows.

On iOS 17 and later, Home Screen widgets show an **eye** button next to their title. Tap it to hide amounts on all Tandem widgets (they show `••••`) and tap again to show them, without opening Tandem. It works alongside **Hide budget amounts** in the app, which always hides them.

## iOS 18 Control Center, Lock Screen, and Action Button controls

On iOS 18 and later, Tandem registers two native controls you can place in **Control Center**, swap onto the **Lock Screen** bottom buttons, or assign to the **Action Button**:

- **Add transaction**: Opens Tandem straight to a new transaction form.
- **Scan receipt**: Opens Tandem’s on-device receipt camera scanner for a new transaction.
