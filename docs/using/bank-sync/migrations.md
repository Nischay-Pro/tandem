# Import from another app and Start fresh

Move historical transactions from another budgeting app into Tandem, or clone an existing budget with today's balances and no old transactions. Both tools live under **Settings → Your data** and run on this device without sending your export files to a Tandem service. They are hidden for the sample budget and when no budget is open, and unavailable in read-only mode.

![Workflow diagram for Import from another app and Start fresh](../../images/diagrams/migration-workflow-light.svg)

## Import from another app

![Import from another app wizard choosing source app and target budget](../../images/screenshots/pages/page-migration-wizard-light.webp)

Open **Settings → Your data → Import from another app** to walk through the four steps:

1. **Choose source and target:** pick **New budget** (leaves your current budget untouched and creates an unencrypted copy named `<current budget> (<source>)`) or **Current budget** (unlock encrypted budgets first).
2. **Pick your file:** choose the CSV export or zipped `.ynab4` folder on this device.
3. **Review and options:** adjust the import options and tap Continue to import your file.
4. **Done:** review how many transactions, accounts, categories, monthly budgets (YNAB4), and skipped rows were processed.

### Supported importers

| Source               | File format                                                | What imports                                                                                 | Good to know                                                                                                                                                                                                                                                                                                                                                                                                                                                                            |
| -------------------- | ---------------------------------------------------------- | -------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **YNAB4 (desktop)**  | Zipped `.ynab4` folder (`Budget.ymeta` and `Budget.yfull`) | Transactions, payees, categories used by transactions or budgets, and monthly budget amounts | Only accounts with transactions are created, and all are added as on-budget accounts. Splits are imported as separate transactions, transfers are not linked together, and flags are added to notes as `#flag-<color>`. Built-in income categories appear under `Income (Imported)` if your budget already has an income group. Zip files are limited to **50 MiB** (**256 MiB** unpacked). Detailed warnings and skipped out-of-range monthly budgets aren't shown in the summary yet. |
| **YNAB (web / CSV)** | `Register.csv` exported from YNAB                          | Accounts, payees, amounts, category groups, memos, flags, and cleared status                 | Flags are added to notes as `#flag-<color>`. Transfers appear as plain payee names and are not linked between accounts.                                                                                                                                                                                                                                                                                                                                                                 |
| **Mint**             | Legacy transactions CSV                                    | Transactions, categories, accounts, labels, and notes                                        | Works with saved historical Mint exports. Uses the `Transaction Type` column for debits and credits and keeps signed amounts for other rows.                                                                                                                                                                                                                                                                                                                                            |
| **Monarch**          | Transactions CSV                                           | Transactions, merchants, categories, accounts, notes, and tags                               | Keeps Monarch's optional Transaction ID so re-importing the same file into the same account skips rows that are already present.                                                                                                                                                                                                                                                                                                                                                        |
| **Simplifi**         | Transactions CSV                                           | Transactions, accounts, payees, categories, notes, and splits                                | Splits are imported as separate transactions. Blank-date split rows inherit the date, account, and payee from the row above; if that parent row is skipped, its split rows are skipped too.                                                                                                                                                                                                                                                                                             |
| **Firefly III**      | Transactions CSV                                           | Withdrawals, deposits, transfers, opening balances, categories, and accounts                 | Transfers import the outgoing side only and are not linked to the receiving account. Mixed-currency Firefly III files are not filtered automatically in the app yet, so review currencies before importing.                                                                                                                                                                                                                                                                             |

### Import options

- **Run existing budget rules:** off by default so your existing rules don't overwrite imported history.
- **Mark imported transactions as #unreviewed:** optionally tags imported entries so you can review them later.
- **Date format (CSV imports):** defaults to **Auto-detect** (ISO, European dot/dash dates, and unambiguous slash dates work automatically), or choose **Month first (MM/DD/YYYY)** or **Day first (DD/MM/YYYY)** when your file has ambiguous dates like `03/04/2026`.

### Good to know before importing

- **Re-importing into the same budget:** rows whose imported ID already exists in that account are skipped and counted in the skipped total. Choose **New budget** when you want a separate copy to review before switching.
- **File size limits:** CSV exports are read line by line on this device (very long rows over 64 KB or 256 columns are rejected). YNAB4 zip files can be up to **50 MiB** (**256 MiB** unpacked).
- **Dates and numbers:** ISO dates (`YYYY-MM-DD`), European dot/dash dates (`DD.MM.YYYY`, `DD-MM-YYYY`), and unambiguous slash dates (`25/11/2026` or `11/25/2026`) between **1995** and **2100** work automatically. Use the **Date format** option in step 3 if your CSV uses ambiguous dates like `03/04/2026`. Both US amounts (`1,234.56`) and European amounts (`12,50`, `1.234,56`, `1 234,56`) are supported, with `$`/`€`/`£`/`¥` symbols ignored (note: `1.234` with no comma is read as a decimal, not thousands).
- **Currencies:** amounts with more than two decimal places are rounded to two decimals, including zero-decimal currencies like JPY.
- **Encryption:** importing into a **New budget** creates an unencrypted budget. To import into an encrypted **Current budget**, unlock it first.
- **Single-account statements:** for CSV, TSV, OFX, QFX, or QIF statements with date-format selection, use [Statement imports](statement-imports.md) from the account screen instead.
- **Brokerage holdings:** importing brokerage holdings snapshots isn't supported yet.

## Start fresh

![Start fresh sheet choosing a name and what to keep in the new budget](../../images/screenshots/pages/page-fresh-start-light.webp)

Open **Settings → Your data → Start fresh** to clone your current budget into a brand-new budget on your server with today's balances and no old transactions. Your original budget stays untouched.

Pick a name for the new budget and choose what to keep:

- **Categories, groups and goals:** **on** by default; keeps your category structure and goal templates.
- **Payees, rules and schedules:** **on** by default; keeps recurring bills and automation rules.
- **Closed accounts:** **off** by default so archived accounts stay in the original budget.
- **Current month budget amounts:** **off** by default; when off, all budget months are cleared; when on, older months are cleared and carryover is reset.
- **Clear old bank sync links:** **on** by default so the new copy doesn't duplicate live bank syncs.

End-to-end encrypted budgets keep the same encryption key when unlocked before starting fresh.

For full backups, restores, and CSV exports, see [Backups and export](backups.md).
