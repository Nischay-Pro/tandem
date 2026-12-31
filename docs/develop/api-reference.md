# Extension sync API

Tandem's app talks to Actual directly. This optional service syncs sealed
planning records between devices. The machine-readable contract is
[`docs/api/openapi-v1.json`](../api/openapi-v1.json). Regenerate it with
`pnpm api:openapi:generate`.

Every budget route needs an `x-actual-token` header holding the caller's Actual
session token. The service asks Actual whether that session can open the budget.

| Method and path                                               | Purpose                                                                                                                        |
| ------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------ |
| `GET /extension/v1/health/live`                               | The process is running.                                                                                                        |
| `GET /extension/v1/health/ready`                              | Storage is reachable.                                                                                                          |
| `GET /extension/v1/capabilities`                              | API version, release version, commit and build date (`YYYY.M.0-local` for local builds), and features.                         |
| `GET /extension/v1/budgets/{budgetId}/key`                    | The budget's wrapped planning key, or 404.                                                                                     |
| `PUT /extension/v1/budgets/{budgetId}/key`                    | Store a wrapped key (`expectedKeyId` must match the current one, or `null` for the first).                                     |
| `POST /extension/v1/budgets/{budgetId}/key/reset`             | Replace the wrapped key and delete stored planning messages. A mismatched `expectedKeyId` returns 409.                         |
| `GET /extension/v1/budgets/{budgetId}/messages?after=&limit=` | Messages stored after a cursor, in the order the service stored them, with `cursor`, `hasMore` and the budget's Merkle `hash`. |
| `POST /extension/v1/budgets/{budgetId}/messages`              | Store up to 500 sealed messages. Answers with how many were new and the new `hash`.                                            |

## Messages

Planning data syncs the way Actual syncs a budget: each change sets one field of
one record and is stamped with a hybrid logical clock timestamp. Every device
keeps, for each field, the change with the newest timestamp, so devices agree
whatever order changes arrive in. Deleting a record sets its `tombstone` field.

A message carries its `timestamp`, an opaque `cell`, and the base64 `iv` and
`ciphertext`. The cell is a keyed hash of the record type, record id and field,
so the service can't tell which record or field a message changes. The
ciphertext holds the change itself. Its authenticated data binds the budget,
timestamp and cell, so a message can't be moved to another budget, cell or time.

The service keeps only the newest message for each cell and ignores older ones,
so sending a message twice is harmless. The `hash` is the root of a Merkle trie
over the stored timestamps, as in Actual. A device whose own hash differs after
syncing sends all its messages again and reads the feed from `after=0`. Changing
the wrapped key to a new key id drops the budget's messages, and devices then send
them again under the new key.

## Errors

Errors use `{ "error": { "code", "message" } }`. Codes: `bad_request` (400),
`sign_in_required` (401), `budget_forbidden` (403), `key_not_found` (404),
`key_conflict` (409), `quota_exceeded` (413), `rate_limited` (429),
`internal_error` (500), `actual_unavailable` and `storage_unavailable` (503).
