# Install extension sync

Tandem needs only your Actual server. Install this service only if you want
planning records, such as savings goals and debt details, to sync between
devices. See [architecture and trust](../concepts/architecture-and-trust.md).

```mermaid
flowchart LR
  app["Tandem app<br/>(Phone / Tablet)"] -->|HTTPS| proxy["Reverse proxy<br/>(e.g. Nginx / Caddy)"]
  proxy -->|"/ (budget sync)"| actual["Actual Budget server"]
  proxy -->|"/extension/v1/ (sealed planning)"| ext["Tandem Extension Sync"]
  ext -->|"Verify session"| actual
  ext -->|"Ciphertext only"| db[("PostgreSQL")]
```

## Requirements

- Docker with Compose
- An Actual server the service can reach
- An HTTPS reverse proxy for the address the app uses

## Set up

1. Run the setup script. It prompts for an install folder (`./tandem` by
   default, or set `TANDEM_INSTALL_DIRECTORY`) and writes `docker-compose.yml`
   and `.env` into that folder:

   ```sh title="Run the setup script"
   curl -fsSL https://raw.githubusercontent.com/Nischay-Pro/tandem/main/deploy/tandem-setup.sh | bash
   ```

   The script downloads the Compose file and the Nginx helper from the latest
   Tandem release over HTTPS and checks them against the SHA-256 checksums
   published with that release before using them. Set `TANDEM_DEPLOY_REF` to a
   release tag, such as `2026.12.1`, to use another release.

   Verification applies from the first release that ships the
   `Tandem-<version>-deploy.sha256` file. For an older release without it, the
   script warns and installs without verification. Set
   `TANDEM_REQUIRE_CHECKSUMS=1` to stop instead.

2. When asked, enter the Actual address reachable from the container, for
   example `http://actual:5006`. The script saves it as `ACTUAL_SERVER_URL` in
   `.env`.
3. Move into the install folder (default `tandem`) and start the services:

   ```sh title="Start the services"
   cd tandem
   docker compose up -d
   ```

4. Route `/extension/v1/` on your Actual hostname to the service. See
   [reverse proxy](reverse-proxy.md).

:::tip[Check]

The service is ready when
`curl http://127.0.0.1:19753/extension/v1/health/ready` on the server returns
`{"status":"ok"}`. The reverse proxy hides the health checks from outside.

:::
