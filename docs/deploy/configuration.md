# Configuration reference

Extension sync reads these settings from `.env`.

| Setting                   | Required | Meaning                                                                                                                                                                                                          |
| ------------------------- | -------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `ACTUAL_SERVER_URL`       | Yes      | The Actual server address reachable from the container. The service asks it whether a session can open a budget.                                                                                                 |
| `POSTGRES_PASSWORD`       | Yes      | Password for the bundled PostgreSQL database. The setup script generates it.                                                                                                                                     |
| `TANDEM_API_TAG`          | No       | Image tag to run. Defaults to `beta`, the newest weekly release. Use `latest-nightly` for daily builds or a version such as `2026.12.0` to pin one.                                                              |
| `TANDEM_API_HOST_PORT`    | No       | Loopback port for a host-level proxy. Defaults to `19753`.                                                                                                                                                       |
| `TANDEM_EDGE_NETWORK`     | No       | Docker network shared with the reverse proxy. Defaults to `tandem-edge`.                                                                                                                                         |
| `TRUST_PROXY`             | No       | Passed to Fastify's `trustProxy` setting (`"true"`, `"false"`, or a trusted proxy list/CIDR such as `"loopback"` or `"10.0.0.0/8"`) so per-IP rate limiting evaluates the real client IP behind a reverse proxy. |
| `TANDEM_API_MEMORY_LIMIT` | No       | Memory limit for the service container. Defaults to `512m`.                                                                                                                                                      |
| `TANDEM_API_PIDS_LIMIT`   | No       | Process limit for the service container. Defaults to `256`.                                                                                                                                                      |
| `POSTGRES_MEMORY_LIMIT`   | No       | Memory limit for the PostgreSQL container. Defaults to `1g`.                                                                                                                                                     |
| `POSTGRES_PIDS_LIMIT`     | No       | Process limit for the PostgreSQL container. Defaults to `512`.                                                                                                                                                   |
| `TANDEM_LOG_MAX_SIZE`     | No       | Size at which Docker rotates each container's log file. Defaults to `10m`.                                                                                                                                       |
| `TANDEM_LOG_MAX_FILE`     | No       | Number of rotated log files Docker keeps per container. Defaults to `3`.                                                                                                                                         |

The service stores only sealed planning records and wrapped keys. It holds no
Actual credentials.

## Storage limits

Each budget's planning storage is capped so one budget can't fill the server's
disk. Both settings are optional.

| Setting                      | Default      | Meaning                                                                                      |
| ---------------------------- | ------------ | -------------------------------------------------------------------------------------------- |
| `TANDEM_BUDGET_MAX_MESSAGES` | `500000`     | Most planning messages one budget may store. The service keeps one per field of each record. |
| `TANDEM_BUDGET_MAX_BYTES`    | `2147483648` | Most bytes of sealed planning data one budget may store.                                     |

Bytes are counted as sent, in base64. Receipt photos take about 1.8 times their
size once sealed and encoded, so the 2 GiB default fits the app's largest photo
storage limit of 1 GB plus other planning details.

A send that would take a budget past either limit is refused with
`413 quota_exceeded`, and the app shows that the budget's planning storage is
full. The app reads the byte limit from `/extension/v1/capabilities` and warns
in Settings → Receipt photos when the chosen photo storage limit won't fit.
Lowering a limit never removes stored records, so a budget over it can still
shrink.

Only live records count toward either limit. Deleting a record always works,
even when the budget is full, and frees its space. The deletion itself is kept
for 90 days so other devices see it, then removed. A device that hasn't synced
since before a removed deletion downloads the budget's planning data again in
full and drops what was deleted.
