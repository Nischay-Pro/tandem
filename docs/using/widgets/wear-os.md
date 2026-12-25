# Wear OS app

![Wear OS showing Tandem glance, tile, upcoming schedules, and quick add screens](../../images/screenshots/wear-os-showcase.webp)

The Wear OS app links to Tandem on your Android phone directly over Bluetooth, and that link is encrypted end to end between the two devices. Nothing on the watch signs in to Actual or stores a full copy of your budget. The watch only receives lightweight summaries and sends quick-added transactions back to Tandem on your phone. See [Install on a Wear OS watch](../install/wear-os.md) to install it.

## Link your phone

The watch and the phone link once, like a linked device in a messaging app. Every connection after that is encrypted end to end with keys only the two of them hold, including a post-quantum key exchange.

1. Pair the watch with the phone in the watch's own setup, so the two already know each other over Bluetooth. Tandem never scans for devices and never asks for location.
2. Open Tandem on the watch and tap **Link phone**. Allow **Nearby devices** when the watch asks. Tandem needs it to reach the phone.
3. On your phone, open Tandem, go to **Settings → Watch**, and choose **Link a watch**. [Linked watches](index.md#linked-watches) walks through the phone side, and the same page lists and unlinks your watches.
4. The watch shows a QR code. Scan it with the phone. If the camera can't see the watch, tap **Show a code instead** and type the 8-character code on the phone. The watch shows it in two groups of four to make it easier to read. A code is good for a minute, and the watch says when it expired. Switching between the QR code and the code, or trying again, starts a fresh attempt at once and ends the old one. A wrong code reads “The code didn’t match, or your phone stopped answering”. The watch keeps its screen on while a QR code or code is showing. Once you've scanned or typed and the phone is checking, no other watch can interrupt it, and closing the sheet asks first. The link is saved on both devices or on neither.

The watch says **Linked** when it's done, and your budget appears a moment later. If something goes wrong, the watch says why and offers **Try again**. With Bluetooth off on the watch, it says **Turn on Bluetooth on this watch, then try again.** If no phone is paired with the watch in its Bluetooth settings, it says **Pair this watch with your phone in the watch’s Bluetooth settings, then try again.**

**Phone link** at the bottom of the glance shows when the phone last answered and lets you **Unlink** the watch. Unlinking tells the phone to forget the watch, and the watch forgets your budget and any transactions still waiting to send. If the phone answers that it no longer knows the watch, the watch keeps its link and shows **Link again** rather than deleting anything. If you unlink the watch while you are adding an entry, the watch goes back to the glance and nothing is added. Entries you try to add while the watch isn’t linked are turned down with “Not linked”. If an unlink clears entries that were still waiting, the glance says how many weren’t added, or may not have been if one was already sent, until you tap it away. It survives a restart of the watch app. Linking again never carries old entries to the new link; they are counted the same way. If you unlink the watch on your phone instead, the phone tells the watch the next time it connects, and the watch forgets your budget and any transactions still waiting to send, just as if you’d unlinked it on the watch. Transactions it sends after you unlink are never added.

### Keeping the watch up to date

- While the Tandem app is open on the watch, it stays connected and shows changes as soon as the phone has them.
- A tile that's more than a quarter of an hour out of date asks the phone for a fresh summary in the background.
- The watch also asks every half hour, even when nothing is open.
- While **Send summary only after unlock** holds back new numbers, or Tandem can't read an encrypted budget in the background, the watch keeps what it shows. Quick adds still go through.
- When the phone hasn't answered for an hour, the glance says **Phone out of reach** and when it last updated.

With **Hide names too** on in [Privacy mode](../security/privacy-mode.md), the watch gets no account, category, payee or bill names, only dots, and quick add skips the category and payee steps, because a list of identical dots can't be chosen from. The expense is added without a category and shows as uncategorized in Tandem, and the confirm screen says “No category: names are hidden”. The budget name stays.

## Glance view and Quick Add

- **Glance view**: Shows your headline **Left to spend** figure (either per day for the rest of the month or the month’s total), your next upcoming bill, and your pinned categories. Swipe to the side for the bills due in the next month: the first three, then how many more are waiting in Tandem. A bill whose amount varies shows both ends (“$10 to $20”), a rough one starts with “About”, and one that has come is marked **Overdue** or **Due today**. The per-day figure is rounded to the nearest cent.
- **Category details**: Tap a pinned category to see what's **Budgeted**, **Spent**, and **Left** (or **Over**) this month, and its **Recent** transactions.
- **Quick Add (keypad and voice)**: Tap **Add** on the watch to log a new transaction in three quick steps:
  1. Enter the **amount** using the watch keypad or **voice input** (microphone button).
  2. Pick a **category**.
  3. Optionally pick a **recent payee** (or skip).

  The transaction is saved to the account you used last, queued through Tandem on your Android device, and tagged with the watch in Change history.

  An entry is added only to the budget that was open on the watch when you entered it. If you switch budgets in Tandem while the watch is out of reach, the entry isn’t added to the new budget: when it arrives the watch tells you the amount and why. If the entry had already reached the first budget and only the confirmation got lost, the watch counts it as added and nothing is added twice. A category that was deleted in the meantime is turned down with a message instead of adding the entry without a category; choosing no category is still fine. If the budget is an encrypted one that is still locked, the watch says the entry is saved; when the budget is opened and its category is gone by then, the entry waits under [To approve](../features/accounts.md#to-approve) instead of being added without a category. Before your phone has sent its budget to the watch, adding is turned down with “Not ready yet” rather than sending an entry that doesn’t know its budget; try again in a moment. After **Link again**, waiting entries stay only if the phone shows the same budget again, and are otherwise counted as not added.

## Wear OS Tiles

Add Tandem Tiles to your watch carousel for instant swipe-over access:

- **Left to spend**: Displays your headline left-to-spend amount with a quick-add button.
- **Next bill**: Shows your next scheduled bill, due date, and amount.

## Wear OS Complications

Add Tandem Complications directly to your watch face:

- **Left to spend** (with category picker): Tracks either your overall budget left to spend or a single category you choose when configuring the complication.
- **To budget**: Displays how much money is waiting to be assigned.
- **Next bill**: Displays your next upcoming bill and when it is due.

While amounts are hidden or the budget is locked, a complication shows `•••` or **Locked** in the same shape the watch face asked for. A ring-shaped **Left to spend** with no category to track, or a watch face shape Tandem doesn't offer, stays empty.
