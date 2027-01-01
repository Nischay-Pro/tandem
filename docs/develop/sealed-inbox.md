# Sealed automation inbox

For developers changing how automation adds to an encrypted budget while it's
locked. Adding never needs the budget password, while reading what was added does.

## Keys

- On unlock, Tandem makes a key pair for the budget: P-384, plus ML-KEM-768
  where the device has it. The private keys are kept only in the budget's
  encrypted vault, while the public key is kept on the device in the clear
  (`internal:inbox-public-key-v2:<budget>`).
- The public key is the uncompressed P-384 point (97 bytes), followed by the
  ML-KEM-768 public key (1184 bytes) when the pair is hybrid.
- The key id is the first 16 bytes of SHA-256 over that whole public key, so it
  covers both halves.
- A new pair is made when the budget password changes, or when the device has
  ML-KEM and the newest pair doesn't, as after updating an iPhone to iOS 26 or
  later. The vault keeps the last four pairs, and any older pair a waiting entry
  was sealed to.
- Removing the budget or signing out deletes the inbox file and forgets the
  public key. Both wait, or warn, while entries are still in the file.
- Downloading the budget again keeps the file, and moves the key pairs and added
  entry ids into the new vault.
- A sync reset gives the file a new budget id. Once the new budget is open, each
  entry the old vault opens is sealed again for it under the same entry id, and
  leaves the old file only after that. The old vault stays while one waits.

## Platforms

Entries never leave the device that sealed them, so each platform uses its own
ML-KEM and its own private key encoding.

- **Android, every API level:** Bouncy Castle's lightweight ML-KEM-768
  classes, called directly rather than through a JCA provider.
- **iOS 26 and later:** CryptoKit's `MLKEM768`. It's Swift-only, so the app
  hands a `MlKemBridge` to `PostQuantumInbox.install` at launch.
- **iOS 16 to 18:** no ML-KEM. Pairs are P-384 only and entries are version 2.

`seal` writes version 3 when the public key has an ML-KEM half and the device
has ML-KEM, and version 2 otherwise. `open` reads both, and version 1 is rejected.

## Entry format (version 3, hybrid)

| Bytes | Field                                    |
| ----- | ---------------------------------------- |
| 1     | Version, `0x03`                          |
| 16    | Key id                                   |
| 16    | Entry id, random                         |
| 97    | Ephemeral P-384 public key, uncompressed |
| 1088  | ML-KEM-768 ciphertext                    |
| 12    | AES-GCM nonce, random                    |
| rest  | AES-256-GCM ciphertext and 16-byte tag   |

1. A fresh ephemeral P-384 key pair per entry: ECDH with the budget's P-384
   key. A fresh ML-KEM-768 encapsulation to the budget's ML-KEM key.
2. HKDF-SHA256, 32 bytes:
   - secret = P-384 shared secret ‖ ML-KEM shared secret
   - salt = ephemeral public key ‖ ML-KEM ciphertext ‖ budget public key (both
     halves)
   - info = `tandem-inbox/v3|<budget id>|<key id hex>`
3. AES-256-GCM with the additional data = the 1230-byte header ‖ budget id.

Like X-Wing, both shared secrets and both transcripts go into the KDF, so the
entry key stays secret while either P-384 or ML-KEM holds.

## Entry format (version 2, P-384)

| Bytes | Field                                    |
| ----- | ---------------------------------------- |
| 1     | Version, `0x02`                          |
| 16    | Key id                                   |
| 16    | Entry id, random                         |
| 97    | Ephemeral P-384 public key, uncompressed |
| 12    | AES-GCM nonce, random                    |
| rest  | AES-256-GCM ciphertext and 16-byte tag   |

1. A fresh ephemeral key pair per entry: ECDH with the budget's P-384 key.
2. HKDF-SHA256: salt = ephemeral public key ‖ budget P-384 public key, info =
   `tandem-inbox/v2|<budget id>|<key id hex>`, 32 bytes.
3. AES-256-GCM with the additional data = the 142-byte header ‖ budget id.

Every key is used once, so a nonce never repeats under a key. Changing any
header byte, or opening the entry for another budget, fails the tag check.

The plaintext is JSON with the caller's fields as given, the source app and
the time. Only the amount's sign, the account, date and cleared flag are
checked before sealing. The rest is checked when the entry is added.

## Inbox file

One file per budget in no-backup app storage. Each line is appended whole and
synced:

- `e <base64 entry>` for an entry.
- `x <entry id hex>` when Undo takes an entry back before it's added.

A line cut short by a crash is closed before the next append, so it costs only
that entry.

## Adding entries on unlock

When the vault is open and saved, before each sync:

1. Read the inbox in order and skip withdrawn and already added entry ids.
2. Open each entry with the vault's keys. One that fails stays in the file.
3. Add it through the outbox like any automation write: payee matching, the
   external-id repeat check and Actual's rules on sync. The entry id, as a UUID,
   is the transaction's id, so an entry added before a crash is found and
   not added again.
4. Record the entry id in the vault, then move on. One that can't be added stays
   in the file and is tried again next time.
5. Take the added and withdrawn lines out of the file: the rest is written to a
   new file that replaces the old one in one step.
6. Publish the newest public key.

Callers are told "Saved. It will be added when you next open Tandem." and the
notification shows no amount, payee or account.
