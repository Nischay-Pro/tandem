#!/usr/bin/env bash
set -euo pipefail

project_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
test_root="$(mktemp -d)"
trap 'rm -rf -- "$test_root"' EXIT
fake_bin="$test_root/bin"
mkdir -p "$fake_bin"

cat > "$fake_bin/docker" <<'SH'
#!/usr/bin/env bash
set -euo pipefail
case "${1-} ${2-}" in
  "compose version") exit 0 ;;
  "network inspect") [[ -e "$TANDEM_SETUP_TEST_NETWORK" ]] ;;
  "network create") touch "$TANDEM_SETUP_TEST_NETWORK" ;;
  "compose --project-directory") exit 0 ;;
  *) printf 'Unexpected Docker command: %s\n' "$*" >&2; exit 1 ;;
esac
SH

cat > "$fake_bin/curl" <<'SH'
#!/usr/bin/env bash
set -euo pipefail
destination=""
url=""
write_out=""
while (($#)); do
  case "$1" in
    --output) shift; destination="$1" ;;
    --write-out) shift; write_out="$1" ;;
    *) url="$1" ;;
  esac
  shift
done
printf '%s\n' "$url" >> "$TANDEM_SETUP_TEST_URLS"
if [[ "$url" == https://api.github.com/* ]]; then
  printf '[{"tag_name": "nightly"}, {"tag_name": "2026.12.7"}, {"tag_name": "2026.12.6"}]'
  exit 0
fi
file="${url##*/}"
if [[ "$file" == SHA256SUMS || "$file" == *-deploy.sha256 ]]; then
  [[ "${TANDEM_SETUP_TEST_NO_CHECKSUMS:-0}" != 1 ]] || exit 7
  status="${TANDEM_SETUP_TEST_CHECKSUMS_STATUS:-200}"
  if [[ "$status" != 200 ]]; then
    printf 'Not Found\n' > "$destination"
    [[ -z "$write_out" ]] || printf '%s' "$status"
    exit 0
  fi
  (cd "$TANDEM_SETUP_TEST_SOURCE" && sha256sum docker-compose.yml example.env) > "$destination"
  printf '%s  configure-docker-nginx.sh\n' \
    "$(sha256sum "$TANDEM_SETUP_TEST_NGINX_HELPER" | cut -d ' ' -f 1)" >> "$destination"
  [[ -z "$write_out" ]] || printf '200'
elif [[ "$file" == configure-docker-nginx.sh ]]; then
  cp "$TANDEM_SETUP_TEST_NGINX_HELPER" "$destination"
else
  cp "$TANDEM_SETUP_TEST_SOURCE/$file" "$destination"
  if [[ "${TANDEM_SETUP_TEST_TAMPER:-}" == "$file" ]]; then
    printf '# tampered\n' >> "$destination"
  fi
fi
SH

cat > "$fake_bin/openssl" <<'SH'
#!/usr/bin/env bash
set -euo pipefail
printf '%064d' 1
SH

cat > "$test_root/nginx-helper" <<'SH'
#!/usr/bin/env bash
printf 'No matching HTTPS Nginx site was detected.\n'
SH
chmod +x "$fake_bin"/*

export TANDEM_SETUP_TEST_URLS="$test_root/urls"
install_directory="$test_root/tandem"
printf 'beta\nhttp://actual:5006\n' |
  PATH="$fake_bin:$PATH" \
    TANDEM_INSTALL_DIRECTORY="$install_directory" \
    TANDEM_SETUP_TEST_SOURCE="$project_root/deploy" \
    TANDEM_SETUP_TEST_NGINX_HELPER="$test_root/nginx-helper" \
    TANDEM_SETUP_TEST_NETWORK="$test_root/network" \
    TANDEM_DEPLOY_BASE_URL=https://downloads.invalid/deploy \
    bash "$project_root/deploy/tandem-setup.sh" > "$test_root/first-run.log"

test -s "$install_directory/docker-compose.yml"
test -s "$install_directory/.env"
test "$(stat -c '%a' "$install_directory/.env")" = 600
grep -Fq 'TANDEM_API_TAG=beta' "$install_directory/.env"
grep -Fq 'POSTGRES_PASSWORD=' "$install_directory/.env"
test "$(grep -c '^ACTUAL_SERVER_URL=' "$install_directory/.env")" -eq 1
grep -Fqx 'ACTUAL_SERVER_URL=http://actual:5006' "$install_directory/.env"
! grep -Fq 'AUTH_TOKEN_ENCRYPTION_KEY=' "$install_directory/.env" || exit 1
# shellcheck disable=SC2016 # matches the literal Compose variable text
grep -Fq 'image: ghcr.io/nischay-pro/tandem-api:${TANDEM_API_TAG:-beta}' \
  "$install_directory/docker-compose.yml"
test "$(find "$install_directory" -mindepth 1 -maxdepth 1 -type f | wc -l)" -eq 2
! grep -Eq 'tandem-api@sha256|DATABASE_URL_FILE|(PASSWORD|SECRET|KEY|TOKEN)_FILE=' \
  "$install_directory/docker-compose.yml" "$install_directory/.env" || exit 1
test -e "$test_root/network"
grep -Fq 'docker compose pull' "$test_root/first-run.log"

environment_before="$(sha256sum "$install_directory/.env" | cut -d ' ' -f 1)"
printf 'stale Compose\n' > "$install_directory/docker-compose.yml"
PATH="$fake_bin:$PATH" \
  TANDEM_INSTALL_DIRECTORY="$install_directory" \
  TANDEM_SETUP_TEST_SOURCE="$project_root/deploy" \
  TANDEM_SETUP_TEST_NGINX_HELPER="$test_root/nginx-helper" \
  TANDEM_SETUP_TEST_NETWORK="$test_root/network" \
  TANDEM_DEPLOY_BASE_URL=https://downloads.invalid/deploy \
  bash "$project_root/deploy/tandem-setup.sh" > "$test_root/second-run.log"
test "$environment_before" = "$(sha256sum "$install_directory/.env" | cut -d ' ' -f 1)"
grep -Fq 'Keeping existing .env unchanged.' "$test_root/second-run.log"
! grep -Fq 'stale Compose' "$install_directory/docker-compose.yml" || exit 1

custom_directory="$test_root/custom"
printf 'my-tag\nhttps://budget.example.com/actual\n' |
  PATH="$fake_bin:$PATH" \
    TANDEM_INSTALL_DIRECTORY="$custom_directory" \
    TANDEM_SETUP_TEST_SOURCE="$project_root/deploy" \
    TANDEM_SETUP_TEST_NGINX_HELPER="$test_root/nginx-helper" \
    TANDEM_SETUP_TEST_NETWORK="$test_root/network" \
    TANDEM_DEPLOY_BASE_URL=https://downloads.invalid/deploy \
    bash "$project_root/deploy/tandem-setup.sh" > "$test_root/custom-run.log"
grep -Fq 'TANDEM_API_TAG=my-tag' "$custom_directory/.env"
grep -Fqx 'ACTUAL_SERVER_URL=https://budget.example.com/actual' "$custom_directory/.env"

sed -i 's/^ACTUAL_SERVER_URL=.*/ACTUAL_SERVER_URL=/' "$custom_directory/.env"
printf 'http://actual-server:5006\n' | PATH="$fake_bin:$PATH" \
  TANDEM_INSTALL_DIRECTORY="$custom_directory" \
  TANDEM_SETUP_TEST_SOURCE="$project_root/deploy" \
  TANDEM_SETUP_TEST_NGINX_HELPER="$test_root/nginx-helper" \
  TANDEM_SETUP_TEST_NETWORK="$test_root/network" \
  TANDEM_DEPLOY_BASE_URL=https://downloads.invalid/deploy \
  bash "$project_root/deploy/tandem-setup.sh" > "$test_root/fill-url.log"
grep -Fqx 'ACTUAL_SERVER_URL=http://actual-server:5006' "$custom_directory/.env"
grep -Fq 'TANDEM_API_TAG=my-tag' "$custom_directory/.env"
test "$(stat -c '%a' "$custom_directory/.env")" = 600

printf 'beta\nhttp://actual:5006\n' |
  PATH="$fake_bin:$PATH" HOME="$test_root/home" \
    TANDEM_INSTALL_DIRECTORY=\~/tilde \
    TANDEM_SETUP_TEST_SOURCE="$project_root/deploy" \
    TANDEM_SETUP_TEST_NGINX_HELPER="$test_root/nginx-helper" \
    TANDEM_SETUP_TEST_NETWORK="$test_root/network" \
    TANDEM_DEPLOY_BASE_URL=https://downloads.invalid/deploy \
    bash "$project_root/deploy/tandem-setup.sh" > "$test_root/tilde-run.log"
test -s "$test_root/home/tilde/.env"
test ! -e "$test_root/home/~"

if printf 'beta\nactual:5006\n' | PATH="$fake_bin:$PATH" \
  TANDEM_INSTALL_DIRECTORY="$test_root/no-url" \
  TANDEM_SETUP_TEST_SOURCE="$project_root/deploy" \
  TANDEM_SETUP_TEST_NGINX_HELPER="$test_root/nginx-helper" \
  TANDEM_SETUP_TEST_NETWORK="$test_root/network" \
  TANDEM_DEPLOY_BASE_URL=https://downloads.invalid/deploy \
  bash "$project_root/deploy/tandem-setup.sh" > "$test_root/no-url.log" 2>&1; then
  echo 'Setup accepted an Actual server address without http:// or https://.' >&2
  exit 1
fi
test ! -e "$test_root/no-url/.env"

if printf 'bad@sha256\n' | PATH="$fake_bin:$PATH" \
  TANDEM_INSTALL_DIRECTORY="$test_root/invalid" \
  TANDEM_SETUP_TEST_SOURCE="$project_root/deploy" \
  TANDEM_SETUP_TEST_NGINX_HELPER="$test_root/nginx-helper" \
  TANDEM_SETUP_TEST_NETWORK="$test_root/network" \
  TANDEM_DEPLOY_BASE_URL=https://downloads.invalid/deploy \
  bash "$project_root/deploy/tandem-setup.sh" > "$test_root/invalid.log" 2>&1; then
  echo 'Setup accepted a digest instead of a Docker tag.' >&2
  exit 1
fi
test ! -e "$test_root/invalid/.env"

printf 'beta\nhttp://actual:5006\n' |
  PATH="$fake_bin:$PATH" \
    TANDEM_INSTALL_DIRECTORY="$test_root/released" \
    TANDEM_SETUP_TEST_SOURCE="$project_root/deploy" \
    TANDEM_SETUP_TEST_NGINX_HELPER="$test_root/nginx-helper" \
    TANDEM_SETUP_TEST_NETWORK="$test_root/network" \
    bash "$project_root/deploy/tandem-setup.sh" > "$test_root/released.log"
grep -Fq 'Using the deployment files from Tandem 2026.12.7.' "$test_root/released.log"
grep -Fxq 'https://raw.githubusercontent.com/Nischay-Pro/tandem/2026.12.7/deploy/configure-docker-nginx.sh' \
  "$TANDEM_SETUP_TEST_URLS"
grep -Fxq 'https://github.com/Nischay-Pro/tandem/releases/download/2026.12.7/Tandem-2026.12.7-deploy.sha256' \
  "$TANDEM_SETUP_TEST_URLS"
! grep -Fq '/main/deploy' "$TANDEM_SETUP_TEST_URLS" || exit 1

printf 'beta\nhttp://actual:5006\n' |
  PATH="$fake_bin:$PATH" \
    TANDEM_INSTALL_DIRECTORY="$test_root/legacy" \
    TANDEM_SETUP_TEST_SOURCE="$project_root/deploy" \
    TANDEM_SETUP_TEST_NGINX_HELPER="$test_root/nginx-helper" \
    TANDEM_SETUP_TEST_NETWORK="$test_root/network" \
    TANDEM_SETUP_TEST_CHECKSUMS_STATUS=404 \
    TANDEM_ALLOW_UNVERIFIED=1 \
    bash "$project_root/deploy/tandem-setup.sh" > "$test_root/legacy.log" 2>&1
grep -Fq 'this release has no checksum file; installing without verification' "$test_root/legacy.log"
test -s "$test_root/legacy/docker-compose.yml"
test -s "$test_root/legacy/.env"

for failure in TANDEM_SETUP_TEST_TAMPER=docker-compose.yml TANDEM_SETUP_TEST_TAMPER=example.env \
  TANDEM_SETUP_TEST_NO_CHECKSUMS=1 TANDEM_SETUP_TEST_CHECKSUMS_STATUS=500 \
  "TANDEM_SETUP_TEST_TAMPER=example.env TANDEM_SETUP_TEST_CHECKSUMS_STATUS=200" \
  TANDEM_SETUP_TEST_CHECKSUMS_STATUS=404 \
  "TANDEM_ALLOW_UNVERIFIED=0 TANDEM_SETUP_TEST_CHECKSUMS_STATUS=404" \
  "TANDEM_ALLOW_UNVERIFIED=1 TANDEM_DEPLOY_BASE_URL=https://downloads.invalid/deploy TANDEM_SETUP_TEST_CHECKSUMS_STATUS=404"; do
  read -r -a failure_environment <<< "$failure"
  if printf 'beta\nhttp://actual:5006\n' | env "${failure_environment[@]}" PATH="$fake_bin:$PATH" \
    TANDEM_INSTALL_DIRECTORY="$test_root/unverified" \
    TANDEM_SETUP_TEST_SOURCE="$project_root/deploy" \
    TANDEM_SETUP_TEST_NGINX_HELPER="$test_root/nginx-helper" \
    TANDEM_SETUP_TEST_NETWORK="$test_root/network" \
    bash "$project_root/deploy/tandem-setup.sh" > "$test_root/unverified.log" 2>&1; then
    printf 'Setup installed deployment files without a matching checksum (%s).\n' "$failure" >&2
    exit 1
  fi
  test ! -e "$test_root/unverified/.env"
  test ! -e "$test_root/unverified/docker-compose.yml"
  if [[ "$failure" == *TAMPER* ]]; then
    grep -Fq 'does not match its published checksum' "$test_root/unverified.log"
  else
    grep -Fq 'Could not download the checksums' "$test_root/unverified.log"
  fi
  ! grep -Fq 'installing without verification' "$test_root/unverified.log" || exit 1
done

if PATH="$fake_bin:$PATH" \
  TANDEM_INSTALL_DIRECTORY="$test_root/released" \
  TANDEM_SETUP_TEST_SOURCE="$project_root/deploy" \
  TANDEM_SETUP_TEST_NGINX_HELPER="$test_root/nginx-helper" \
  TANDEM_SETUP_TEST_NETWORK="$test_root/network" \
  TANDEM_DEPLOY_BASE_URL=https://downloads.invalid/deploy \
  TANDEM_DEPLOY_CHECKSUMS_URL=http://downloads.invalid/SHA256SUMS \
  bash "$project_root/deploy/tandem-setup.sh" > "$test_root/insecure-checksums.log" 2>&1; then
  echo 'Setup downloaded checksums over plain HTTP.' >&2
  exit 1
fi

sed -i 's/^TANDEM_EDGE_NETWORK=.*/TANDEM_EDGE_NETWORK=edge=other/' "$test_root/released/.env"
if PATH="$fake_bin:$PATH" \
  TANDEM_INSTALL_DIRECTORY="$test_root/released" \
  TANDEM_SETUP_TEST_SOURCE="$project_root/deploy" \
  TANDEM_SETUP_TEST_NGINX_HELPER="$test_root/nginx-helper" \
  TANDEM_SETUP_TEST_NETWORK="$test_root/network" \
  TANDEM_DEPLOY_BASE_URL=https://downloads.invalid/deploy \
  bash "$project_root/deploy/tandem-setup.sh" > "$test_root/equals-network.log" 2>&1; then
  echo 'Setup cut TANDEM_EDGE_NETWORK at its first equals sign.' >&2
  exit 1
fi
grep -Fq 'TANDEM_EDGE_NETWORK must be a Docker network name' "$test_root/equals-network.log"

if printf 'beta\nhttp://actual:5006\n' | PATH="$fake_bin:$PATH" \
  TANDEM_INSTALL_DIRECTORY="$test_root/insecure" \
  TANDEM_SETUP_TEST_SOURCE="$project_root/deploy" \
  TANDEM_SETUP_TEST_NGINX_HELPER="$test_root/nginx-helper" \
  TANDEM_SETUP_TEST_NETWORK="$test_root/network" \
  TANDEM_DEPLOY_BASE_URL=http://downloads.invalid/deploy \
  bash "$project_root/deploy/tandem-setup.sh" > "$test_root/insecure.log" 2>&1; then
  echo 'Setup downloaded deployment files over plain HTTP.' >&2
  exit 1
fi
test ! -e "$test_root/insecure/.env"

for query_url in 'http://actual:5006/?a=b' 'http://actual:5006/#top'; do
  if printf 'beta\n%s\n' "$query_url" | PATH="$fake_bin:$PATH" \
    TANDEM_INSTALL_DIRECTORY="$test_root/query" \
    TANDEM_SETUP_TEST_SOURCE="$project_root/deploy" \
    TANDEM_SETUP_TEST_NGINX_HELPER="$test_root/nginx-helper" \
    TANDEM_SETUP_TEST_NETWORK="$test_root/network" \
    TANDEM_DEPLOY_BASE_URL=https://downloads.invalid/deploy \
    bash "$project_root/deploy/tandem-setup.sh" > "$test_root/query.log" 2>&1; then
    echo 'Setup accepted an Actual server URL with a query or fragment.' >&2
    exit 1
  fi
  test ! -e "$test_root/query/.env"
done

echo 'Tandem setup writes one root docker-compose.yml and .env, asks for the Actual server URL, refreshes Compose, preserves settings, verifies download checksums (skipped only on explicit opt-in for releases without them), and uses a mutable API tag.'
