# Backups and export

![Export and backup screen with Back up now, automatic backups, encryption and restore](../../images/screenshots/pages/page-export-light.webp)

Open **Settings → Export and backup** to back up your budget and Tandem extras, restore a backup, or export your transactions. The screen has five parts: the last backup and **Back up now**, **Automatic backups**, **Encryption**, **Restore**, and **Export**.

## Full budget + Tandem extras backup

A Tandem backup is one file with the budget open in Tandem and its Tandem extras:

- **Your Actual budget**: Actual's own budget database. An unencrypted backup is a zip that Actual's web app can import as is.
- **Tandem extras**: what Tandem keeps beside the budget, such as savings goals (with the goal timeline's **Each month** amount), debt and deposit terms, the debt payoff order and extra payment, the What if and Extra money inputs, retirement settings, pay schedules, reimbursements, shared bills, transaction templates, saved searches and custom reports. Receipt photos go in too while **Include in backups** is on under [Receipt photos](receipt-scanning.md#receipt-photos).

A backup is for one budget. To back up another budget, switch to it first.

The budget always goes in first. If receipt photos don't fit into what the device has free, the newest go in and Tandem says how many didn't, right after **Back up now** and beside the automatic backup's status. It also says how many changes haven't reached your Actual server yet: those aren't in the backup. Every backup is opened and checked before Tandem calls it saved. If the check fails, Tandem says so and deletes no older backup.

At the top of the screen Tandem shows **Last backup** and its date, with _automatic_ after it when the newest one was made automatically (or **No backup yet**), when the next automatic backup is due, whether backups are **Encrypted** or **Not encrypted**, and any problem with automatic backups.

## Back up now

Tap **Back up now**. Tandem downloads the budget from your Actual server, adds the Tandem extras, and opens the share sheet so you can save the file or send it anywhere. The file is named after the budget and the date. An encrypted backup ends in `.tandembackup`, an unencrypted one in `.zip`.

If it can't, Tandem says why, for example:

- _Tandem couldn't reach the Actual server to download the budget._ Check the connection and try again.
- _This device isn't signed in to the Actual server._ Sign in, then try again.
- _The budget is locked._ Unlock it with its budget encryption password, then try again.
- _Encrypted budgets need an encrypted backup._ Set a passphrase.

## Automatic backups

1. Under **Automatic backups**, tap **Back up**.
2. Choose **Daily**, **Every 3 days**, **Weekly** or **Monthly**. Choose **Off** to stop. A note above the choices says where backups go: a folder you choose on this device, and WebDAV too if you set that up.
3. If you haven't picked a place yet, Tandem asks for a folder. You can change it any time under **Save to**.

Tandem makes the first backup within seconds of turning backups on and choosing a folder, and again when you change the folder. After that the status says _Next backup after_ a date, or _soon_ while a new folder is waiting for its first copy. The page updates by itself when a backup finishes.

Tandem keeps the newest seven backups of each budget in the folder and deletes older ones. It never deletes the backup it has just made, or one dated later than that, as from a device whose clock is ahead, so the folder can sometimes hold more than seven. It writes each file under a temporary name first, so a half-written backup never looks complete.

Automatic backups are made from the copy of the budget on this device, without contacting your Actual server. If that copy hasn't synced in a day or more, the status says _Backed up the budget as last synced_ and the date. They back up the budget that's open in Tandem.

An automatic backup is skipped, and the status says why, when:

- No budget is open, or this device is signed out.
- The budget was never opened in Tandem, so there's no copy on the device.
- The budget is end-to-end encrypted and has no backup passphrase. The status says _Automatic backups paused until a passphrase is set_.
- The device can't read the saved passphrase any more. The status says _set your backup passphrase again_. See [When a saved sign-in or key can't be read](../security/app-lock.md#when-a-saved-sign-in-or-key-cant-be-read).
- The budget is end-to-end encrypted and doesn't allow background sync. Turn on **Schedule background sync** in [Sync preferences](bank-connections.md#configurable-sync-intervals).

When a backup fails, the status shows _Last backup failed_ and the reason, such as _Tandem can't reach the backup folder_.

### On Android

Pick any folder the Android file picker offers. Backups run in the background at the interval you chose, even while Tandem is closed.

A backup that runs while Tandem is closed shows a silent progress notification in the **Backups** channel. Turn that channel off in Android's notification settings to hide it.

### On iPhone and iPad

Choose any folder in Files under **Save to**, iCloud Drive included, and restore from it on a new device. iOS makes the backup when Tandem opens or refreshes in the background, so the screen says _Backups are made when Tandem opens or refreshes in the background_. A [WebDAV upload](#webdav-automatic-backup-upload) waiting for the network also goes up then. Background refreshes run only while [Schedule background sync](bank-connections.md#configurable-sync-intervals) is on, over the networks sync is allowed to use, and iOS decides when they happen.

## Backup encryption

Under **Encryption**, turn on **Encrypt backups**:

1. Enter a **Backup passphrase** of at least 8 characters.
2. Enter it again under **Confirm backup passphrase**.
3. Tap **Save**.

Every backup made from then on, by **Back up now** or automatically, is encrypted with this passphrase. Tandem keeps it in this device's secure storage and never shows it again. Tandem can't recover it, so keep it somewhere safe: without it, an encrypted backup can't be opened.

- **Change passphrase** sets a new one for future backups. Backups you already made still need the passphrase they were made with.
- Turning **Encrypt backups** off asks **Stop encrypting backups?** New backups can then be opened by anyone with the file. Backups you've already made stay encrypted.
- Backups of an end-to-end encrypted budget are always encrypted. The switch says _Always on for an end-to-end encrypted budget_, and Tandem asks you to **Set a passphrase** before the first backup.
- On a device without secure storage, the switch says _Not available on this device_.

Encrypted backups use AES-256-GCM, with the key derived from your passphrase by PBKDF2-HMAC-SHA512. Actual's web app can't import an encrypted backup directly. Restore it in Tandem.

## WebDAV automatic backup upload

Automatic backups can also be copied to a WebDAV folder, such as one on Nextcloud, ownCloud, Synology or another NAS. **WebDAV folder** shows under **Automatic backups** once a schedule is on.

1. Tap **WebDAV folder**.
2. Enter the **Folder address**, for example `https://cloud.example/remote.php/dav/files/sam/Tandem`. Use an `https://` address, or `http://` only on your local network.
3. Enter your **Username** and **Password**.
4. Tap **Check and save**. Tandem signs in and checks the folder, creating it if it doesn't exist yet. The password is kept in this device's secure storage.

Each automatic backup is then uploaded to that folder too, and older copies there are removed the same way, keeping the newest seven per budget. You can use WebDAV without a device folder. Turn on **Encrypt backups** so your WebDAV server only ever receives encrypted files.

Under **Back up using**, choose **Wi-Fi only** or **Wi-Fi or mobile data** for WebDAV uploads. Hotspots and metered Wi-Fi count as mobile data, and on iPhone and iPad so does Wi-Fi in Low Data Mode. Until a suitable network is there, the status says the upload is waiting, for example _Saved to the folder. WebDAV waits for Wi-Fi_. Backups saved to a folder on the device don't use the network.

To stop, open **WebDAV folder** and tap **Stop uploading**. Tandem forgets the folder and its password. Copies already on the server stay there.

If the check fails, Tandem says what went wrong, such as _The WebDAV username or password was rejected_ or _Couldn't reach the WebDAV server_.

[Planning details sync](bank-connections.md#planning-details-sync) can use the same WebDAV folder and password, and can set it up from Sync preferences without a backup schedule. Changing the folder or password in either place changes it for both. **Stop uploading** also stops planning details from syncing through WebDAV until you set it up again.

## Backup file format

- An unencrypted backup is a zip: `db.sqlite` and `metadata.json` (Actual's export), `tandem-planning.json` (Tandem extras) and one `receipts/<id>` entry per receipt photo. Entries Tandem doesn't know are ignored.
- An encrypted backup is that zip sealed in chunks of 1 MiB. All numbers are big-endian.
- Header: `TNDMBK02` (the version), the PBKDF2 iteration count (4 bytes) and the salt (16 bytes).
- Each chunk: a mark (`0` more follow, `1` last), the length of what follows the nonce (4 bytes), a fresh 12-byte nonce, then the AES-256-GCM ciphertext and tag.
- The authenticated data is `tandem-budget-backup/v2|<the 28 header bytes in lowercase hex>|<chunk number from 0>|<mark>`, so a changed header and a cut off, moved or repeated chunk are refused.
- The key comes from the passphrase by PBKDF2-HMAC-SHA512.

## Preview before restore

Tap **Restore from a backup file** and pick a file. Tandem opens:

- Tandem backups, encrypted (`.tandembackup`) or not (`.zip`).
- A budget exported from Actual's web app.
- A backup of Tandem extras only.

Tandem copies the file to the device first, without loading it into memory. A large or slow file shows **Copying the backup** with the megabytes so far and a **Cancel** button, and Cancel stops the copy and removes what was copied. A backup over 1 GB, or one that needs more memory than the device has free, shows _This backup is too large to open on this device._ When the free storage can't hold it, Tandem says _There isn't enough free storage to open this backup._ The picked file is deleted when you cancel, leave the screen, sign out or switch budget. While the app is locked it is kept for up to 10 minutes, so you can fetch a passphrase from a password manager. An encrypted backup then asks for its passphrase again.

If the file is encrypted, Tandem asks for the **Backup passphrase** it was made with, then tap **Open**.

Tandem then shows what's in it: the **Budget** name and **Budget size**, when the backup was **Made on**, how many **Tandem extras** it holds, and whether the **Backup file** is encrypted. Nothing changes until you confirm.

Then choose where it goes:

- **Restore as a new budget**: uploads a copy to your Actual server as a new budget named as you choose (it starts as the original name with "(restored)" added), brings in its Tandem extras, and opens it here. The budget you have open stays as it is. An end-to-end encrypted budget asks for its **Budget encryption password** before you restore and keeps the same encryption key. Tap **Restore as new budget**.
- **Restore only the Tandem extras**: brings the extras into the budget you have open and replaces the matching ones on every device that shares it. It also replaces the amounts typed in this budget's plans on this device. The budget itself isn't changed. Tap **Restore extras**.

A file with only Tandem extras offers only the second choice. Tandem doesn't replace a budget on this device only, because the next sync with Actual would undo it.

A damaged receipt photo doesn't stop the restore: everything else comes back and Tandem says how many photos couldn't be restored. Damage inside an encrypted backup can't be skipped, and the file doesn't open.

The extras are brought in all at once: if anything stops the restore, none of them are. The screen shows how far it got, and leaving it doesn't stop a restore that is already writing; a notice says how it ended and stays until you close it. If Tandem was closed during a restore, it says so when you next open it, until you close that message or a restore succeeds; restore the backup again.

If the new budget is restored but its extras couldn't be brought in, Tandem says so. Open the restored budget and restore the extras from the same backup. Restoring isn't possible while [read-only](../security/app-lock.md#lock-editing-read-only-mode) is on.

## CSV transaction export

To analyze your spending in a spreadsheet, tap **Export transactions (CSV)** under **Export**, pick a time range and tap **Export CSV**:

- **This month**
- **This year** (the default)
- **Last year**
- **Everything**

Ranges count from today, not from the month open in Budget. Tandem makes the file on this device and opens the share sheet. It's named after the budget and the period, such as `household-2026.csv`.

The file has the columns **Date**, **Account**, **Payee**, **Category**, **Amount**, **Notes** and **Status**, newest first:

- A split transaction appears as one row per split.
- **Amount** is a plain number with two decimals, negative for money out.
- **Status** is **Reconciled**, **Cleared** or **Not cleared**.
- Text that starts with `=`, `+`, `-` or `@` gets a leading `'` so spreadsheets don't run it as a formula.

A CSV export isn't a backup and can't be restored.

To migrate historical data from another budgeting app or clone a budget with today's balances, see [Import from another app and Start fresh](migrations.md).
