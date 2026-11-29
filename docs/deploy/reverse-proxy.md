# Reverse proxy

The app connects to your Actual server's HTTPS address. Only extension sync
needs a route of its own.

Define the rate-limit zone (`zone=tandem_api`) and upstream (`upstream tandem_api`)
in Nginx's `http {}` context using `deploy/nginx/tandem-upstreams.conf.example`.
Then add this location to the server block that serves Actual, before Actual's
catch-all:

```nginx
location ^~ /extension/v1/ {
    limit_req zone=tandem_api burst=60 nodelay;
    limit_req_status 429;
    client_max_body_size 256k;
    proxy_pass http://tandem_api;
    proxy_set_header Host $host;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto $scheme;
    add_header Cache-Control "no-store" always;
}
```

The full location example lives in `deploy/nginx/tandem-locations.conf.example`,
and `deploy/configure-docker-nginx.sh` adds it to a Docker Nginx for you after
you approve the change.

Also set `TRUST_PROXY` in `.env` (for example, to your reverse proxy's IP or
Docker network CIDR; see [configuration](configuration.md)) so per-IP rate
limiting in the service sees each client's real IP rather than the proxy's
address.
