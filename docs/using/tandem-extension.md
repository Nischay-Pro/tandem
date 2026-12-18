# Extension Sync

![Sync Center with the Extension sync card below the sync status](../images/screenshots/pages/page-sync-center-light.webp)

![Sync preferences with Planning details sync and the Tandem Extension Sync option](../images/screenshots/pages/page-sync-preferences-light.webp)

Tandem talks directly to your **Actual Budget** server — the exact same way Actual's own web and desktop apps do. You do **not** need any extra server to use Tandem for day-to-day budgeting.

:::info[Optional service]

The **Tandem Extension Sync Service** is an **optional** self-hosted service you can run alongside Actual if you want **Tandem-only planning records** (such as savings goals, debt payoff plans, retirement room, shared bills, and transaction templates) to sync across multiple devices with end-to-end encryption.

:::

---

## 1. Do You Need the Tandem Extension?

- **Actual Budget is always the source of truth** for your financial ledger: accounts, transactions, categories, monthly budgets, schedules, rules, and payees all sync **directly** between Tandem and your Actual server with **zero extra services required**.
- **If you use Tandem on one device** (or only care about syncing your Actual budget): you do **not** need the Tandem Extension. All planning features still work locally on this device and can be backed up manually.
- **If you use Tandem on multiple devices** (e.g., a phone and a tablet, or two household devices) and want your **Tandem-only planning records** to stay in sync between them: deploy the optional Tandem Extension Sync Service alongside your Actual server.
- **Resilient by design**: If the extension service is ever offline or removed, Tandem keeps working normally. Your budget continues syncing directly with Actual, and planning edits wait locally on this device until the extension service is reachable again.

---

## 2. Direct Actual Sync vs. Tandem Extension Sync

| Data / Feature                                           | Syncs directly with Actual? | Syncs via Tandem Extension? | Notes                                                                    |
| -------------------------------------------------------- | --------------------------- | --------------------------- | ------------------------------------------------------------------------ |
| Accounts and balances                                    | **Yes**                     | No                          | Stored in Actual's ledger and synced via `/sync/sync`.                   |
| Transactions, splits and transfers                       | **Yes**                     | No                          | Offline edits queue locally and sync directly to Actual.                 |
| Categories and monthly budget amounts                    | **Yes**                     | No                          | Calculations match Actual's own budget engine.                           |
| Payees, rules and schedules                              | **Yes**                     | No                          | Managed directly with your Actual server.                                |
| Savings goals and timelines                              | No                          | **Yes**                     | Tandem-only planning record (`planning.*`), sealed E2EE.                 |
| Debt payoff plans and terms (APR, min payment)           | No                          | **Yes**                     | Attached to your Actual debt accounts without modifying Actual's ledger. |
| Retirement profiles and contribution room                | No                          | **Yes**                     | Tracks limits, targets, and contributions across devices.                |
| Relocation / residence history and pension estimates     | No                          | **Yes**                     | Multi-jurisdiction residence periods and pension projections.            |
| Shared bills and reimbursements                          | No                          | **Yes**                     | Tracks splits, member shares, and pending reimbursements.                |
| Transaction templates, custom reports and saved searches | No                          | **Yes**                     | Reusable templates, custom report layouts, and search filters.           |
| Snoozed budget targets                                   | No                          | **Yes**                     | Targets set aside for this month. Actual's notes are left unchanged.     |
| Multi-currency account settings and exchange rates       | No                          | **Yes**                     | Per-account currency overrides, account kinds/icons, and deposit terms.  |
| Foreign transaction fees and recent currencies           | No                          | **Yes**                     | Each account's fee settings and the currencies used recently.            |
| Custom payment message formats                           | No                          | **Yes**                     | Formats you taught Tandem in **Settings → Automation**.                  |
| Household / planning settings and ignored checkups       | No                          | **Yes**                     | Checkup dismissals, preferences, device names and who owns accounts.     |

---

## 3. Architecture and End-to-End Encryption

Tandem keeps your **Actual budget sync** and **Tandem Extension planning sync** completely separate. Budget data never passes through the extension service, and the extension service never sees plaintext planning data.

```mermaid
flowchart LR
    subgraph Devices["Your Devices (Phones & Tablets)"]
        D1["Tandem Device A<br/>Local SQLite + Keystore/Keychain"]
        D2["Tandem Device B<br/>Local SQLite + Keystore/Keychain"]
    end

    subgraph Server["Your Self-Hosted Server (HTTPS Reverse Proxy)"]
        RP["Reverse Proxy<br/>(Caddy / Nginx / Traefik)"]
        Actual["Actual Budget Server<br/>(/sync/*, /account/*)"]
        Ext["Tandem Extension Sync Service<br/>(/extension/v1/*)"]
        PG[("PostgreSQL<br/>(Ciphertext Only)")]
    end

    D1 <-->|"Direct Budget Sync<br/>(Accounts, Transactions, Budgets)"| RP
    D2 <-->|"Direct Budget Sync<br/>(Accounts, Transactions, Budgets)"| RP
    D1 <-->|"E2EE Planning Records<br/>(AES-256-GCM Ciphertext)"| RP
    D2 <-->|"E2EE Planning Records<br/>(AES-256-GCM Ciphertext)"| RP

    RP -->|"Default routes"| Actual
    RP -->|"/extension/v1/*"| Ext
    Ext -->|"Validate x-actual-token<br/>& budget access"| Actual
    Ext <--> PG
```

### How Encryption Keys Work

Every planning record is sealed on this device with **AES-256-GCM** under a per-budget random planning key stored in Android Keystore or iOS Keychain. Records sync as per-field changes, like Actual's own sync messages. Each change is sealed with its budget, timestamp and an opaque field identifier bound into its authenticated data, so changes cannot be replayed or moved across budgets or records.

How that planning key is shared with your other devices depends on whether your Actual budget uses end-to-end encryption:

1. **For end-to-end encrypted Actual budgets**:
   - Tandem wraps the budget's planning key using the **budget's own Actual encryption key** (which is derived from your Actual budget password and never leaves your devices).
   - When you open the same encrypted budget on another device and unlock it with your Actual budget password, Tandem automatically unwraps the planning key and begins syncing planning records — no extra key to copy.
   - Changing the budget's password in Actual doesn't replace the planning key. A lost device that kept it can still read planning details synced afterwards, for as long as it can still reach them through the extension service or the shared folder. Tandem never replaces the planning key on its own, and **Replace the key** is only offered for budgets that use a recovery key, so to shut a lost device out, also take away its access to your server or shared folder.
   - After a password change, a device that already syncs planning details moves the planning key under the new key on its next sync once it's unlocked with the new password. Until then, a device still unlocked with an older password shows **Needs the current budget password** in the [Sync Center](sync-center.md#extension-sync) instead of asking for a recovery key, and a device unlocked with the new password shows **Planning details use an older budget password**.
   - **Turning encryption on or off in Actual** doesn't strand planning details. The next time a device that already syncs them opens the budget, it re-wraps the same planning key the new way and uploads only that: under the budget's Actual key once Actual encrypts it, or under a recovery key once it doesn't. Which way to go comes from your Actual server, asked right then, never from the device's own copy of the budget, so a device that hasn't caught up yet can't move the key back — without an answer from the server, nothing moves. The shared key also records, in the clear, whether it's wrapped under a budget key or a recovery key, so a device that can't open it asks for the right one. Every device that syncs planning details arrives at that same recovery key, so two devices doing this at once agree, and Tandem asks you to save it like any new recovery key. It waits while read-only is on, and uploads nothing unless the key it holds matches the one on the server.
   - Until a device has done that, a new device on an encrypted budget whose planning key is still wrapped under a recovery key shows **Needs your recovery key** and offers **Scan QR code** and **Enter recovery key**, as an unencrypted budget does. Once the key works, that device re-wraps the planning key under the budget's Actual key itself.

2. **For unencrypted Actual budgets**:
   - Because there is no Actual encryption key to wrap with, Tandem generates a dedicated **planning recovery key** so the extension server still stores **only ciphertext**.
   - Once planning details first sync for the budget, Tandem shows the recovery key with **Copy key** and **Share key** so you can keep it in a password manager. It waits for that sync, so a device still waiting for another device's key isn't asked to save one of its own. It asks once for each recovery key — a new key, such as after you start over, is asked about again. **Copy key** marks the copy as sensitive, so the system hides its preview and keyboards leave it out of their clipboard history. On iPhone and iPad, it stays on this device and clears after two minutes. **Settings** marks **Planning recovery key** **Needs attention**, and its page keeps a **Save your recovery key** reminder, until you tap **I’ve saved it**.
   - To connect a second device, open **Settings** > [Planning recovery key](security/app-lock.md#planning-recovery-key) on the first device and tap **Show as QR**, then tap **Scan QR code** on the new device and point it at the code. The code holds the recovery key and a short tag for the budget, so the new device turns down a code for another budget. You can also view the key as text on the first device and enter it on the new one with **Enter recovery key**.
   - If you lose a device, you can replace the key from **Settings** > [Planning recovery key](security/app-lock.md#planning-recovery-key) on a device you still have, as long as it still syncs with the current key: Tandem generates a new planning key and recovery key, re-encrypts every planning record, and uploads them again. The lost device cannot decrypt any future updates, and your remaining devices simply enter the new recovery key.

#### If you lose every device

- **Encrypted budget**: open the budget on a new device and unlock it with the budget's Actual password. Tandem unwraps the planning key with it, so nothing else is needed. If the planning key is still wrapped under a recovery key, as before Actual encrypted the budget, a new device shows **Needs your recovery key** until a device that already syncs planning details moves the key under the budget's Actual key, or you scan or enter the recovery key. If the password changed in Actual since, unlock it with the current one. The planning key only moves under the current password when a device that already syncs planning details opens the budget with it — until then, the new device shows **Planning details use an older budget password**. If no device that syncs planning details is left, tap **Start over without the recovery key** in the [Sync Center](sync-center.md#extension-sync) and confirm: it works as described for unencrypted budgets below, except that the new planning key moves under the budget's current Actual key on the next sync, so there is no recovery key to save.
- **Unencrypted budget**: enter the recovery key you saved. Tandem checks it against the synced planning details before keeping it: **That key doesn’t open this budget’s planning details. Nothing changed.** means it's not the right key, and **Couldn’t check this key. Connect to your server or shared folder, then try again.** means Tandem couldn't reach them to check. Either way the key you had stays. Without it, nothing can open the planning details synced so far, and the new device shows **Needs your recovery key**. Tap **Start over without the recovery key** in **Settings** > [Planning recovery key](security/app-lock.md#planning-recovery-key) or the [Sync Center](sync-center.md#extension-sync) and confirm. Tandem then:
  - makes a new planning key and recovery key and replaces the shared key with them
  - deletes every planning change synced so far, from the extension service or the shared folder
  - keeps this device's own planning details, encrypts them with the new key, and uploads them again
  - shows the new recovery key to save

  Planning details that only the lost devices had are gone. Any other device still on the old key shows **Needs your recovery key** until you enter the new one there. Only someone whose Actual session can open the budget can start over, the same check every other extension request passes. Tandem starts over only while the shared key is still the one this device failed to open.

  <details>
  <summary>Edge cases: concurrent or interrupted start-overs</summary>

  - **Already started over elsewhere**: if another device already started over, **Another device already started over. Enter its recovery key.** shows, nothing is deleted, and the button stays hidden (even after Tandem restarts) until the shared key changes again. If the server doesn't say which key it holds, the button stays hidden the same way: the next sync learns which key that is, and the button stays hidden while the server still holds it. So if the device that started over is lost before anyone saves its new recovery key, the other devices can't start over again while that key stays on the server.
  - **Nothing to reset**: when this device can open the synced planning details after all, or nothing has synced yet, Tandem says so instead and deletes nothing.
  - **Dismissing messages**: each message stays until you dismiss it. **Another device already started over. Enter its recovery key.** also clears once this budget syncs again (such as after you enter that key), and the unfinished start-over message clears once a sync settles that start over.
  - **Interrupted start-over**: Tandem keeps the new recovery key before it asks the server, so leaving the screen can't lose it. If something fails before this device switches to the new key, the old recovery key comes back on the next sync that reaches the server or folder. If it fails after the switch but before the request goes out, the next sync asks the server and, since it holds another key, the old recovery key comes back. If the connection drops or Tandem closes mid-way, the next planning sync (in the app or in the background) checks which key the server holds:
    - Took the new one → Tandem keeps it and asks you to save it
    - Holds another key → the old recovery key comes back
    - Holds no key at all → Tandem keeps both, and that same sync shares this device's key under the new recovery key
  - Entering a recovery key or replacing the key finishes that check first. While it can't, replacing the key shows **An earlier start over hasn’t finished. Sync planning details, then try again.**
  - Tandem asks your Actual server, right then, how the budget is encrypted, and starts over only when the server says it isn't, or that it's encrypted with the key this device has the budget open with. Without an answer from the server, **Connect to your server to start over.** shows instead, and a budget encrypted with a key this device doesn't have never starts over. If your Tandem server is too old to start over, **Update your Tandem server to start over.** shows in place of the button.

  </details>

### Authentication (No Extra Accounts)

The Tandem Extension Sync Service has **no separate user accounts or passwords**. Every request from Tandem carries your existing Actual session token (`x-actual-token`). Before accepting a read or write, the extension service asks your Actual server whether that session is allowed to open that budget — so a budget ID alone grants nothing.

Planning records sync each time the budget syncs, including [background sync](bank-sync/bank-connections.md#planning-details-sync) while Tandem is closed.

Concurrent edits from two devices merge field by field, as in Actual: edits to different fields both survive, the newest edit of the same field wins, and a deletion wins until the record is saved again. Devices that were offline catch up whatever order the changes arrive in.

Planning changes appear in [Change history](features/change-history.md) with an **Extension** label, and can be undone and redone there. An undo is a new change that syncs like any other, so a field edited again on another device since keeps that newer value. Planning changes waiting to upload are listed under **Tandem extension** in [Pending changes](offline-sync-and-conflicts.md#pending-changes).

For full threat-model details on what each component can see, read [Architecture and trust](../concepts/architecture-and-trust.md) and [Trust and security](../deploy/trust.md).

---

## 4. How to Deploy and Connect

The fastest way to run the Tandem Extension Sync Service is with Docker Compose alongside your existing Actual server:

1. **Generate the Compose stack** with the setup script (`deploy/tandem-setup.sh`), which writes `docker-compose.yml` and `.env` and asks for your internal `ACTUAL_SERVER_URL` (for example `http://actual:5006`):
   ```sh title="Run the setup script and start the stack"
   curl -fsSL https://raw.githubusercontent.com/Nischay-Pro/tandem/main/deploy/tandem-setup.sh | bash
   docker compose up -d
   ```
2. **Route `/extension/v1/` on your Actual hostname** to the extension service in your HTTPS reverse proxy (Caddy, Nginx, or Traefik — or use the optional Nginx helper).
3. **Verify readiness**: on the server, `curl http://127.0.0.1:19753/extension/v1/health/ready` should return `{"status":"ok"}`. The reverse proxy keeps the health checks private.
4. **Connect in Tandem**: Once `/extension/v1/` is reachable on your Actual server address, Tandem detects the extension service automatically using your existing Actual sign-in — no separate server URL is needed.

### When Tandem finds the service

Tandem checks your Actual server for the extension service with the version check it already makes after you sign in and each time the app comes to the foreground. It asks only your own server. Tandem forgets a service it found only when the server answers that it isn't there — a timeout or a busy server keeps what Tandem last knew.

- **During setup**, **You're all set.** shows **Tandem Extension Sync found on your server**. **Turn on** syncs planning details through it, and **Skip** keeps them on this device. If another device already shares this budget's planning details, Tandem then asks for that device's recovery key, with **Scan QR code** and **Enter recovery key**. See [Finish setup](install/connect.md#finish-setup).
- **Later**, planning details sync through the service on their own unless you chose another way, so most devices are never asked. Whenever this device needs another device's recovery key, a notice appears at the top of the main screens: **Tandem Extension Sync found on your server. Another device already syncs planning details through it. Scan the QR code it shows for its recovery key, or enter the key, to sync them here too.** **Scan QR code** and **Enter recovery key** open the [Planning recovery key](security/app-lock.md#planning-recovery-key) page with the scanner or the key field. The close button hides the notice for this budget until Tandem restarts.

Tandem offers the service once per server, however you typed its address: any answer, or planning details syncing through the service, is remembered on this device. The recovery key notice doesn't depend on that answer: it shows whenever this device needs the key, including after you tapped **Turn on** during setup and left before entering it. Neither shows when you chose **Off**, a WebDAV folder or a folder on this device, while the budget is read-only or still locked, or for sample data. An encrypted budget shows the notice only while its planning key is still wrapped under a recovery key, as before Actual encrypted it. See [How encryption keys work](#how-encryption-keys-work).

---

## 5. Sync Through a Shared Folder

If you don't run the extension service, planning details can sync through a folder your devices share instead. Choose it under **Settings → Sync preferences → Planning details sync** on each device:

- **WebDAV folder**: a folder on Nextcloud, a NAS or another WebDAV server. If WebDAV isn't set up yet, choosing it opens the setup right there — no backup schedule is needed. Automatic backups use the same folder and password as [WebDAV folder](bank-sync/backups.md#webdav-automatic-backup-upload), so changing it in one place changes both.
- **iCloud Drive or Files folder** (iPhone and iPad): a folder you pick in Files, iCloud Drive included.
- **Folder on this device** (Android): a folder you pick, such as one a cloud storage app keeps in step with your other devices.

The choice belongs to the device and is off by default. Every device that shares the budget's planning details needs the same folder. Tandem syncs right after you change it.

It carries exactly the same per-field changes as the extension service, so status, pending changes, change history and undo work the same, edits made offline wait on the device, and devices converge.

**What the folder holds.** Files whose names start with `tandem-planning-`, next to your backups:

- One key file per budget, holding the planning key wrapped the same way the extension service stores it.
- Each device's own numbered batches of changes, and now and then a snapshot that replaces its older batches. A device only ever writes and deletes its own files, so devices never overwrite each other.

Every batch and snapshot is encrypted again as a whole with the planning key, bound to its file name, so the WebDAV server sees no names, amounts, record types or record IDs, and a changed, renamed or half-uploaded file is refused. File names carry only random device IDs, file numbers, and short tags derived from the budget and the key. A file that can't be read yet is skipped and read again on the next sync. If a device's own files go missing, it uploads its changes again.

**iCloud Drive and other cloud folders.** Tandem reads and writes the folder through the system's file coordination, so iCloud Drive sees each change as it happens. A file iCloud hasn't downloaded to this device yet starts downloading and is read on the next sync. Until the key file is there, planning details wait.

**When it stops working.** Sync preferences and the [Sync Center](sync-center.md#extension-sync) say what went wrong and how to fix it: set up WebDAV again when the server rejects the password, or pick the folder again when Tandem lost permission to it or it was moved or deleted. While the server can't be reached, planning details wait and sync on a later try.

**Adding a device.** Keys work the same as with the extension service: an encrypted budget's devices unwrap the planning key with the budget's own key once you unlock it, and an unencrypted budget needs the recovery key from **Settings** > [Planning recovery key](security/app-lock.md#planning-recovery-key) on the first device: scan it with **Scan QR code** from **Show as QR**, or enter it. If you replace the key, each device moves to new files and deletes its old ones. Replacing the key works only from a device that still syncs with the current key. If you lose every device, the same rules as [above](#if-you-lose-every-device) apply: unlock an encrypted budget with its Actual password, or enter the saved recovery key, or **Start over without the recovery key**, which deletes every device's planning files in the folder and uploads this device's planning details again under a new key. If Tandem closes before it finishes deleting, the next sync deletes the files left under the old key. A folder can't refuse a write the way the extension service does, so if two devices start over in the same folder at the same moment, both may think they won. The one whose key didn't stay in the folder then shows **Needs your recovery key** — enter the other device's recovery key there.

### Deployment and Technical References

- [Install extension sync](../deploy/install.md) — step-by-step Docker Compose setup
- [Configuration reference](../deploy/configuration.md) — environment variables and ports
- [Reverse proxy](../deploy/reverse-proxy.md) — routing `/extension/v1/` alongside Actual
- [Back up and restore](../deploy/backup-restore.md) — PostgreSQL backup and recovery
- [Trust and security](../deploy/trust.md) — zero-knowledge storage and session validation
- [Extension sync API](../develop/api-reference.md) — HTTP endpoints, message sync, and error codes
