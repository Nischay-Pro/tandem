# Statement imports

![Everyday checking account with the Import button beside Add, Reconcile and Balance](../../images/screenshots/pages/page-account-detail-everyday-checking-light.webp)

If you prefer not to link a bank, or your bank is not covered by a sync provider, you can import bank statements directly into Tandem. Reading the file, mapping its columns and comparing it with the account all happen **on this device**, against its copy of your budget.

## Supported file formats

- **CSV** (`.csv`) and other delimited files. Tandem works out whether values are separated by commas, semicolons, tabs or pipes, and skips a bank's intro lines above the header and summary lines at the end.
- **TSV** (`.tsv`): tab-separated statements.
- **OFX** (`.ofx`): Open Financial Exchange files.
- **QFX** (`.qfx`): Quicken Financial Exchange files.
- **QIF** (`.qif`): Quicken Interchange Format files.
- **Excel** (`.xlsx`): the sheet that was open when the file was saved, read like a CSV file.
- **CAMT.053** (`.xml`): the ISO 20022 statement many European banks offer.

Old `.xls` files and password-protected workbooks can't be opened: save them as `.xlsx` without a password. Formulas show the result saved in the file, and date cells are read as dates. A number with three decimals is skipped, since it could also mean thousands.

In a CAMT file, a batch payment is split into its payments only when each one says its own amount. Otherwise it's imported as one transaction with the batch's total.

Tandem reads the format from the file's contents, not its name. If a file with one of these endings isn't readable text, Tandem says it may be damaged or saved in another format. Export it from your bank again.

PDF statements can't be read: "Export a CSV, Excel, QIF, OFX, QFX, or CAMT file from your bank." Other limits:

- Files up to 10 MB.
- Up to 1,000 transactions at a time.
- Transactions dated before January 1, 1995 are skipped, and so are zero-value rows.
- Amounts are read with your budget's number format and decimal places. Sync the budget once first so Tandem knows them.

## How to import a statement

You can bring a statement file into Tandem in several ways:

1. **From the account**: open the account and tap **Import**, or **Import statement** on an account with no activity yet. Choose a file from local storage or cloud drives.
2. **From the App Menu**: **Import a statement** opens the Accounts list with **Pick an account to import into**. Tap the account, and its file picker opens. Closed accounts aren't offered. Close the message, or leave the list, to cancel.
3. **Android Open with or Share**: download a statement from your bank's app or browser, tap **Open with** and choose **Import into Tandem**, or tap **Share** and choose **Add to Tandem**.
4. **iOS Files, Mail**: open a statement attachment from Mail or the Files app and share it to Tandem.
5. **Drag and drop**: drop the file onto Tandem, for example on iPad or a tablet.

For a shared or dropped file, Tandem opens Accounts and says "Choose the account to import statement.csv into." (with your file's name). On iOS, it shows "Reading statement…" while it reads the file. If you open another file while one is still being read, Tandem uses the newer one. Open the account, and the import starts. Close the message to cancel.

Importing isn't available for a closed account or in [read-only mode](../security/app-lock.md#lock-editing-read-only-mode).

## Column mapping and date format

For a CSV, TSV or Excel file, Tandem guesses each column from its name, in English and some German, Dutch, Spanish and French bank formats, or from the values when a name doesn't say. If it can't find a date and an amount, it opens the column editor.

1. Tap **File columns** → **Change** to open the editor (**Done** closes it).
2. Pick the column for each field, or **Not used**:
   - **Date** (required).
   - **Amount** for one signed amount column, or **Debit** and **Credit** for separate money-out and money-in columns.
   - **Reference**: the bank's own transaction id, if the file has one. It helps spot repeats.
   - **Payee** and **Notes**.
3. Under **Date format**, choose **MM/DD/YYYY** or **DD/MM/YYYY** if the dates are ambiguous.

Tandem remembers your columns and date format for that account and the same set of column headers, so the next statement from the same bank is read the same way.

QIF files also show **Date format**. OFX, QFX and CAMT files need no setup.

If some rows can't be read, Tandem says "Couldn't read 3 rows. They will be skipped." with the first issue, such as a date that doesn't fit the chosen format or an ambiguous amount.

## Preview and duplicate matching

Before any transaction is saved to your budget, Tandem compares every row with the account's transactions in Actual ("Comparing with this account…"). You need to be signed in for this. Otherwise it says "Connect to Tandem to check for duplicates and import this statement." with **Try again**.

New payees are written in title case, as Actual's own import writes them, so `ABC Corp` becomes `Abc Corp`. The preview shows each name as it is in the file.

### How rows are matched

- **Already in Actual**: a row imported before, by this or another statement, is recognized and skipped. An OFX, QFX or CAMT row with the bank's id is recognized by that id with the same amount. A CSV, Excel or QIF row has no id, so Tandem uses the date, amount and payee, and counts repeats. The device that imported a row remembers the date, amount and payee its file gave, so the same file is recognized even when you matched its rows to transactions with other dates or corrected an amount later. One case can't be told apart: a second purchase with the same date, amount and payee, when the first one isn't in this file. It is listed under **Skipped**. Tap it, then **New**, to add it. If most of the file was imported before, Tandem says "You've imported this statement before. Rows already in Actual are skipped."
- **Matched**: a row pairs with a transaction in Actual only when the signed amount is exactly the same and the dates are within 7 days of each other. It is matched on its own only when there is exactly one such transaction and no other row could take it. A transaction that may be a different purchase is left for you to pair: the bank gave it another id, it has the bank's id with another amount, or it came from another import and its own row may not be in this file. Similar payee or note words rank the choices but never create a match.
- **Choose**: when several transactions in Actual fit, the row is left for **Later** until you pick one. When several rows from the same merchant on the same day have the same amount, Tandem asks you to pair each one with its transaction.
- **Duplicate**: a row that repeats an earlier row in the same file. If both have the same bank reference, it is skipped as a duplicate. If they only look the same, it is left for later: "Looks the same as row 4. Import it only if you made both."
- **New**: everything else. Tandem explains why it found no match, for example "Nothing in Actual has this exact amount within 7 days." or "The closest $12.50 in Actual is Mar 3, more than 7 days away."

### Spending shown as positive

Some banks export spending as positive amounts. When at least half of the unmatched rows have the opposite sign of a nearby transaction in Actual, Tandem warns "This statement seems to show spending as positive amounts, so its rows don't match this account." Tap **Reverse signs** to flip every amount and match again. **Undo** flips them back.

For CSV, Excel and QIF files, Tandem remembers the choice per account in Actual's own **Flip amount** setting for that file type, the one Actual's import dialog uses. The next file of the same kind for the account (Excel counts as CSV, as in Actual) starts with its signs reversed, here and in Actual's web app. OFX and CAMT files always keep their signs.

If wrong-signed rows were imported anyway, the account screen offers to fix them. See [Amounts with the wrong sign](bank-connections.md#amounts-with-the-wrong-sign).

### Review and apply

1. Use the filters to look through the rows: **To review** (rows that need a decision), **All**, **Matched**, **New** and **Skipped**. Long lists show 50 rows at a time with **Show more**.
2. Each row shows its payee, amount, date, row number and what will happen to it: **Matched**, **New**, **Duplicate**, **Already in Actual** or **Later**.
3. Tap a row to see why, and to change it:
   - Under **Transactions in Actual**, tap a transaction to match the row to it. Each choice shows its date, how many days apart it is, **similar name** when the words match, **reconciled**, and **paired with row 5** when another row already has it. Choosing a transaction that another row had moves that row back to **Later**.
   - **New** adds the row as a new transaction.
   - **Duplicate** (or **Skip** for a row already in Actual) skips it.
   - **Later** leaves it out of this import.
4. Check the summary above the button, such as "12 matched · 3 new · 2 skipped · 1 for later".
5. Tap **Apply**, which shows the number of changes, such as **Apply 15 changes**.

What Apply does:

- A matched row links to its transaction in Actual. The transaction keeps its payee, category and notes, filling any that are blank from the statement, and saves the bank's id from an OFX, QFX or CAMT row, as Actual does. CSV, Excel and QIF rows have no id to save. Reconciled transactions are never changed, so they never get an id.
- A new row is added after running your budget's rules on it, as Actual's import does.
- Duplicates and rows left for later write nothing.

The import is queued as one change and sent to Actual on the next sync. Statement imports don't go under [To approve](../features/accounts.md#to-approve). Only bank sync and automations add transactions there.
