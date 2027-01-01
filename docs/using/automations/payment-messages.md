# Payment messages

![Automation settings with Add transactions, Review before adding, Read balances and payment notifications](../../images/screenshots/pages/page-automation-light.webp)

When you share a bank SMS, email snippet or payment alert into Tandem (through the Android share sheet or the iOS Share Extension), Tandem opens a new transaction and fills in what it can read: the amount, whether money went in or out, the payee, the account, the date and the bank's reference.

## How Tandem reads a shared message

Tandem reads the first 1,000 characters of the shared text and tries, in order:

1. Your own formats from **Settings → Automation → Payment message formats**.
2. Tandem's built-in formats: card charges, refunds and money received in English, plus UPI and account alerts from Indian banks and payment apps (such as HDFC, SBI and ICICI messages, and "Paid ₹149 to …" from UPI apps).
3. On iPhone and iPad with Apple Intelligence (iOS 26), Apple's on-device model. The message never leaves the device, and Tandem only accepts the model's amount when those digits appear in the message itself.
4. A general reading that looks for an amount next to a currency sign or code, a payee after words like "at", "to" or "from", and words like "received", "credited" or "refund" for money in.

An order confirmation or e-receipt goes to the transaction form's receipt reading instead.

What a format reads goes into the new transaction:

- **Amount** and **In or out** set the amount and its direction.
- **Payee** is matched to an existing payee, or becomes a new one.
- **Account** picks the account whose name contains those digits (for example `4821` matches "Checking 4821"), when exactly one account matches. At least 3 digits are needed.
- **Date** sets the transaction date when Tandem can read it.
- **Reference** is added to the notes as `Ref` and the reference. If a transaction already has that reference, Tandem warns **A payment with reference … was already added. Check this isn't a duplicate.**

You review everything before you save.

## Read payment notifications (Android)

On Android, Tandem can also read payment notifications from apps you choose, such as your bank's app or Google Wallet, and hold each payment it finds under **To approve** on its account.

It's off until you turn it on:

1. Open **Settings → Automation** and, under **Payment notifications**, turn on **Read payment notifications**.
2. Read what Tandem will do, then tap **Agree and continue**. **Not now** leaves it off.
3. Android opens its notification access screen. Allow access for Tandem, then come back.
4. Under **Apps to read**, turn on each app whose payment notifications Tandem should read. Notifications from every other app are ignored.

If notification access is off while the switch is on, the section says **Notification access is off, so Tandem can't read payment notifications.** Tap **Allow access** to open Android's settings again. If Android says the setting is restricted, open Tandem's App info, tap the menu, choose **Allow restricted settings**, and try again.

How it works:

- Each notification is read on this device, without the internet, the same way a shared message is: your own formats first, then the built-in ones, then the general reading. A notification needs an amount and either a known format or payment wording, such as "debited", "paid" or "card", so offers with a price are skipped.
- Tandem keeps only the payment it found, never the notification's text. It posts a notification only when it can't save a payment, for example because the account for new transactions is closed, so you can add it by hand. That notification gives the reason and the bank's text, except for an encrypted budget or with **Hide budget amounts** on, and the lock screen never shows either.
- The account is the one whose name contains the card or account digits, otherwise the account new transactions start in. The bank's reference is used as the repeat check.
- Banks and payment apps often post several notifications for one payment. Tandem adds each payment once: a repeat of the same reference within 3 days, or the same amount and direction within 15 minutes, is skipped. Two equal payments within 15 minutes without a reference are added once, so add the second yourself.
- Each payment gets `#unreviewed` in its notes and waits under [To approve](../features/accounts.md#to-approve) whatever **Review before adding** is set to. Approve it, open it to edit first, or reject it to delete it.
- Nothing is added while **Lock editing** is on or the sample budget is open.
- For a locked [encrypted budget](encrypted-budgets.md), the payment is sealed with the built-in formats and added under **To approve** the next time you unlock it, in the account new transactions start in.

Turning the switch off stops Tandem listening. To remove notification access too, turn it off in Android's notification access settings.

## Add a format

If your bank uses a layout Tandem doesn't read, teach it by example. Custom formats are tried before Tandem's built-in ones.

1. Open **Settings → Automation** and, under **Payment message formats**, tap **Add a format**.
2. Give it a **Name**, such as **Bank texts**.
3. Paste one real payment message from your bank under **A message from your bank**. Tandem spots the amount and a date for you.
4. Under **Tap a label, then the words it covers**, tap a label (**Amount**, **Payee**, **Account**, **Date**, **Reference** or **In or out**), then tap the words in the message it covers. Each label shows what it marked, and marked words take the label's colour.
5. Check the live **Reads:** line, for example `$42.85 out · payee Trader Joe's · account …4821`, then tap **Save**.

Marking words:

- Tap a word next to a mark to extend it, or a marked word to clear the mark.
- Tapping a word elsewhere moves the label's mark there.
- **Amount** is required. Until it's marked, Tandem says **Tap Amount, then the amount in the message.**
- **In or out** marks the word that says the direction. Words containing "credit", "receiv", "deposit", "refund" or "incoming" mean money in. Anything else, or no mark, means money out.

Tandem writes the pattern for you. Numbers you didn't mark, such as a balance, match any number, and spaces match any run of spaces, so the next message from the same bank still reads. **Payee**, **Date** and any mark of several words stretch to fit the next message. Other marks match one word of the same kind.

The marked amount reads digits with commas and up to two decimals after a dot, such as `1,250.00`. For amounts written like `1.250,00`, write the pattern yourself.

Formats belong to the open budget. They're saved as Tandem planning records, so if you run [Tandem Extension Sync](../tandem-extension.md), they sync across your devices.

## Edit or delete a format

Tap a format in the list to open it again. It opens with its marks, or in the pattern field if you wrote the pattern yourself. To delete it, tap **Delete**, then **Delete format**. Tandem stops reading bank messages with it. **Add a format**, **Save** and **Delete** are unavailable while read-only is on.

## Writing the pattern yourself

Turn on **Write the pattern yourself** to edit the regular expression in **Pattern**. Turning it on starts from the pattern your marks made. Turning it off goes back to marking words. Formats you wrote by hand open this way.

Name what each part reads with these named groups:

- `(?<amount>…)`, required: the transaction amount, such as `12.40` or `1,250.00`.
- `(?<type>…)`: the direction word, such as `debited` or `credited`. Money in when it contains "credit", "receiv", "deposit", "refund" or "incoming".
- `(?<payee>…)`: the merchant or other party.
- `(?<account>…)`: the last digits of the account.
- `(?<date>…)`: the transaction date from the alert.
- `(?<ref>…)`: the bank's reference or authorization code.

Patterns ignore case. Before **Save** is enabled, the pattern must:

- not be empty (**Enter a pattern.**) and stay under 500 characters
- name the amount (**Name the amount with `(?<amount>…)`.**)
- avoid a repeat inside a repeat, such as `(a+)+`, which can make matching very slow
- be a valid regular expression
- read your sample message (**The pattern doesn't read the sample message.**).

## Working example

**Sample bank alert:**

```text title="Sample payment alert"
Alert: $42.85 debited from Checking-4821 at Trader Joe's on 2026-11-27. Ref: TXN994182
```

**Pattern:**

```regex title="Matching regex pattern"
\$(?<amount>[0-9,]+\.\d{2})\s+(?<type>debited|credited)\s+(?:from|to)\s+(?<account>[A-Za-z0-9-]+)\s+at\s+(?<payee>.+?)\s+on\s+(?<date>\d{4}-\d{2}-\d{2})\.\s+Ref:\s+(?<ref>\S+)
```

Turn on **Write the pattern yourself**, paste the sample into the message field and the pattern into **Pattern**, and check the live **Reads:** line before tapping **Save**. Marking the same parts on the sample gives an equivalent pattern without writing one. Here the **Account** group reads `Checking-4821`, so only an account whose name contains that text exactly would be matched. Mark or capture just `4821` to match on the digits.
