# Encrypted budgets

End-to-end encrypted Actual budgets keep their password out of memory while locked. Tandem handles automated writes and reads carefully so your budget stays private even when automations fire in the background.

## Automated Writes While Locked (Sealed Automation Inbox)

When you unlock an encrypted budget, Tandem generates a **P-384 key pair** for that budget:

- The **private key** stays strictly inside the budget's encrypted vault.
- The **public key** is saved on this device in the clear so background automations can seal new entries without needing the budget password.

When an automation adds a transaction or transfer while the encrypted budget is locked:

1. Tandem validates the basic fields (amount sign, account, date, cleared flag).
2. It encrypts the payload using a fresh ephemeral **P-384 ECDH** key + **HKDF-SHA256** + **AES-256-GCM** (authenticated against the entry header and budget ID) and appends it to a local, backup-excluded inbox file.
3. The caller receives _"Saved. It will be added when you next open Tandem."_ and Tandem posts a **generic notification with Undo** that shows no amount, payee, or account.
4. The next time you open and unlock the budget in Tandem, Tandem decrypts the sealed entries in order, skips any that were withdrawn via Undo, runs payee matching and the 30-day `externalId` check, adds them to the outbox, and syncs them to Actual (where Actual's rules run).

```mermaid
sequenceDiagram
    participant Caller as Shortcuts / Tasker / Gemini
    participant Inbox as Local Sealed Inbox (No-Backup)
    participant User as User (Notification / App)
    participant Vault as Encrypted Budget Vault
    participant Actual as Actual Budget Server

    Caller->>Inbox: Log transaction while budget is locked
    Note over Inbox: Generate ephemeral P-384 key<br/>ECDH + HKDF-SHA256 + AES-256-GCM<br/>using budget's public key
    Inbox-->>Caller: "Saved. It will be added when you next open Tandem."
    Inbox->>User: Generic notification ("Transaction saved") + Undo

    alt User taps Undo before unlock
        User->>Inbox: Append withdrawal marker (x entry_id)
        Note over Inbox: Entry skipped on unlock
    else User opens & unlocks budget in Tandem
        User->>Vault: Unlock with budget password
        Vault->>Inbox: Read & decrypt sealed entries with vault private key
        Vault->>Vault: Payee matching, 30-day externalId check & outbox enqueue
        Vault->>Actual: Sync transactions (Actual rules run on server)
        Vault->>Inbox: Empty processed inbox file
    end
```

For cryptographic details and the exact binary format, see [Sealed automation inbox](../../develop/sealed-inbox.md).

## Automated Reads for Encrypted Budgets

Background reads cannot prompt for your budget password, so reading balances or firing budget events while an encrypted budget is locked requires storing the unlock key in protected device storage:

- **Android**: Turn on **Schedule background sync** for that encrypted budget so Tandem keeps its background sync key in Android protected storage. Without it, reads fail with `BUDGET_LOCKED (4)`.
- **iOS**: Enable allowing widgets, Siri, and Shortcuts to read the encrypted budget while locked. Without it, reads fail with `BUDGET_LOCKED (4)` and ask you to open Tandem. (Spotlight indexing is always disabled for encrypted budgets regardless of this setting.)
