# Upgrade

Pull the image for the tag in `.env` and recreate the container:

```sh title="Pull and restart extension sync"
docker compose pull tandem-api
docker compose up -d tandem-api
```

`beta` follows the weekly releases and `latest-nightly` the daily builds. Each
release is also tagged with its version, such as `2026.12.0`. Once releases are
promoted after a week, `stable` and `latest` will follow them too.

The service creates or updates its tables on start. To roll back, set
`TANDEM_API_TAG` to the earlier tag and run the same commands.
