# Configuration reference

Extension sync reads these settings from `.env`.

| Setting                   | Required | Meaning                                                                                                                                                                                                          |
| ------------------------- | -------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `ACTUAL_SERVER_URL`       | Yes      | The Actual server address reachable from the container. The service asks it whether a session can open a budget.                                                                                                 |
| `POSTGRES_PASSWORD`       | Yes      | Password for the bundled PostgreSQL database. The setup script generates it.                                                                                                                                     |
| `TANDEM_API_TAG`          | No       | Image tag to run. Defaults to `beta`, the newest weekly release; use `latest-nightly` for daily builds or a version such as `2026.12.0` to pin one.                                                              |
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
