# Reverse proxy

The app connects to your Actual server's HTTPS address. Only extension sync
needs a route of its own.

Define the rate-limit zone (`zone=tandem_api`) and upstream (`upstream tandem_api`)
in Nginx's `http {}` context using `deploy/nginx/tandem-upstreams.conf.example`.
Then add these locations to the server block that serves Actual, before
Actual's catch-all:

```nginx
location ^~ /extension/v1/health/ {
    return 404;
}

location ^~ /extension/v1/ {
    limit_req zone=tandem_api burst=60 nodelay;
    limit_req_status 429;
    client_max_body_size 256k;
    proxy_pass http://tandem_api;
    proxy_http_version 1.1;
    proxy_connect_timeout 5s;
    proxy_send_timeout 60s;
    proxy_read_timeout 60s;
    proxy_set_header Connection "";
    proxy_set_header Host $host;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto $scheme;
}
```

The full location example lives in `deploy/nginx/tandem-locations.conf.example`,
and `deploy/configure-docker-nginx.sh` adds it to a Docker Nginx for you after
you approve the change.

The health checks stay private: the first location answers 404 to outside
requests, while Docker's health check and your own checks on the host reach the
service directly on `127.0.0.1:19753`. With another proxy, block
`/extension/v1/health/` the same way.

The service sets `Cache-Control: no-store` itself, so the location doesn't use
`add_header` and keeps the server block's security headers.

Also set `TRUST_PROXY` in `.env` (see [configuration](configuration.md)) so
per-IP rate limiting in the service sees each client's real IP rather than the
proxy's address. For a Docker Nginx, use the subnet of the `tandem-edge`
network (for example `172.18.0.0/16`), which `configure-docker-nginx.sh` sets
for you. A container's own address can change when it is recreated or the host
restarts. Keep only Nginx and Tandem on `tandem-edge`: any container on it can
pick its own client address. For a proxy on the host, use its exact address.
