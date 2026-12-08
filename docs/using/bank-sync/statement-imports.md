# Statement imports

If you prefer not to link a bank — or your bank is not covered by a sync provider — you can import bank statements directly into Tandem. All parsing, column mapping, and duplicate detection run **100% on this device**.

## Supported file formats

- **CSV** (`.csv`) — with interactive column mapping (date, payee, notes, inflow/outflow or signed amount, delimiter, and date format)
- **TSV** (`.tsv`) — tab-separated statements
- **OFX** (`.ofx`) — Open Financial Exchange files
- **QFX** (`.qfx`) — Quicken Financial Exchange files
- **QIF** (`.qif`) — Quicken Interchange Format files

## How to import a statement

You can bring a statement file into Tandem in three ways:

1. **In-app file picker**: Open the target account (or **Import statement** from the App Menu) and choose a file from local storage or cloud drives.
2. **Android Open-with / Share sheet**: Download a statement from your bank’s app or browser, tap **Share** or **Open with**, and choose **Tandem** (supports both `ACTION_VIEW` and `ACTION_SEND`).
3. **iOS Files, Mail, or drag-and-drop**: Open a statement attachment from Mail or the Files app and share it to Tandem, or drag and drop the file directly into Tandem on iPad.

## Preview and duplicate matching

Before any transaction is saved to your budget:

1. **Preview**: Tandem parses the file on this device and shows every detected transaction with its date, payee, and amount. For CSV/TSV files, you can adjust column mappings, flip inflow/outflow signs, or skip header rows on the fly.
2. **Duplicate matching**: Tandem compares every incoming row against your local account register (checking imported IDs, dates, amounts, and payees) and flags likely duplicates automatically so you do not import the same charge twice.
3. **Review and confirm**: Toggle individual rows on or off, then confirm to queue the selected transactions as local edits. They sync to Actual on the next sync just like any other transaction, and Actual’s rules apply automatically.
