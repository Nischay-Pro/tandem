# Payment messages

When you share a bank SMS, email snippet, or payment alert into Tandem (via the Android Share sheet or the iOS Share Extension), Tandem extracts the amount, direction, payee, account, date, and reference automatically.

If your bank uses an unusual message layout, teach Tandem by example in **Settings → Automation → Payment message formats → Add a format**. Custom formats are **evaluated before Tandem's built-in bank parsers**.

1. Paste one real payment message from your bank. Tandem spots the amount and date for you.
2. Tap a label (**Amount**, **Payee**, **Account**, **Date**, **Reference**, or **In or out**), then tap the words in the message it covers. Tap the next word to extend a mark, or a marked word to clear it.
3. Check the live **Reads:** line, then tap **Save**.

Tandem writes the pattern for you. Numbers you didn't mark, such as a balance, match any number, so the next message from the same bank still reads. To write the regular expression yourself, turn on **Write the pattern yourself**; formats you wrote by hand open that way.

On iPhone and iPad with Apple Intelligence (iOS 26), a message no format recognises is read by Apple's on-device model before Tandem's general rules. The message never leaves the device, and Tandem only accepts the model's amount when those digits appear in the message itself.

> Custom payment message formats are stored as Tandem planning records, so if you run [Tandem Extension Sync](../tandem-extension.md), they sync across your devices automatically.

## Writing the pattern yourself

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

## Working Example

**Sample bank alert:**

```text
Alert: $42.85 debited from Checking-4821 at Trader Joe's on 2026-11-27. Ref: TXN994182
```

**Pattern:**

```regex
\$(?<amount>[0-9,]+\.\d{2})\s+(?<type>debited|credited)\s+(?:from|to)\s+(?<account>[A-Za-z0-9-]+)\s+at\s+(?<payee>.+?)\s+on\s+(?<date>\d{4}-\d{2}-\d{2})\.\s+Ref:\s+(?<ref>\S+)
```

Turn on **Write the pattern yourself**, paste the sample into the message field and the pattern into **Pattern**, and check the live **Reads:** line before tapping **Save**. Marking the same parts on the sample gives an equivalent pattern without writing one.
