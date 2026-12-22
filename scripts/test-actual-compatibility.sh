#!/usr/bin/env bash
# Runs Tandem's direct-sync round trips against the pinned Actual server: budgets are seeded and encrypted with
# Actual's own client, then the Kotlin client edits them and checks Actual reads the same results back.
set -Eeuo pipefail

repository_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$repository_root"

actual_image="ghcr.io/actualbudget/actual:26.12.0@sha256:8d54b6672b0f006b24280899baa16feb84f68b4e79b14040aaaed4227ebe3316"
node_image="node:26.15.0-trixie-slim@sha256:d1bc497dd8ceb2b022365a924f667bca16d1cfe64079911ede70f426a8346818"
container="tandem-actual-compat-$$"
port="${ACTUAL_COMPAT_HOST_PORT:-55006}"
password="compatibility-test-only-password"

dump_container_state() {
  local stop_token
  stop_token="$(od -An -N16 -tx1 /dev/urandom | tr -d " \n")"
  echo "::group::Actual container state and logs"
  echo "::stop-commands::$stop_token"
  docker inspect --format \
    'status={{.State.Status}} exit_code={{.State.ExitCode}} oom_killed={{.State.OOMKilled}} restarts={{.RestartCount}} error={{.State.Error}}' \
    "$container" 2>&1 || true
  docker logs --tail 200 --timestamps "$container" 2>&1 \
    | sed -E -e "s/$password/[redacted]/g" -e 's/("?token"?[=:] *"?)[^"&, ]+/\1[redacted]/Ig' || true
  echo "::$stop_token::"
  echo "::endgroup::"
}

cleanup() {
  local status=$?
  if [ "$status" -ne 0 ]; then
    dump_container_state
  fi
  docker rm --force "$container" >/dev/null 2>&1 || true
  exit "$status"
}
trap cleanup EXIT

docker run --detach --name "$container" --publish "127.0.0.1:$port:5006" "$actual_image" >/dev/null
for _ in $(seq 1 60); do
  curl --silent --fail "http://127.0.0.1:$port/" >/dev/null && break
  sleep 2
done
curl --silent --fail --header "Content-Type: application/json" \
  --data "{\"password\":\"$password\"}" "http://127.0.0.1:$port/account/bootstrap" >/dev/null

docker run --rm --network host --volume "$repository_root:/workspace" --workdir /workspace \
  --env ACTUAL_URL="http://127.0.0.1:$port" --env ACTUAL_PASSWORD="$password" \
  "$node_image" sh -ec '
    if [ ! -d services/api/node_modules/@actual-app/api ]; then
      sh scripts/install-corepack.sh
      pnpm install --silent --frozen-lockfile --filter @tandem-for-actual/api
    fi
    node scripts/actual-fixtures/seed-parity.mjs
    cd services/api && node scripts/encrypt-budget.ts
    node scripts/encrypt-budget.ts "Encrypted household, newer key"
    node scripts/rekey-budget.ts "Encrypted household, newer key"
  '

(
  cd mobile
  ACTUAL_TEST_URL="http://127.0.0.1:$port" ACTUAL_TEST_PASSWORD="$password" ./gradlew \
    :api-client:jvmTest --rerun \
    --tests "*ActualEditsRoundTripTest" --tests "*ActualEncryptedRoundTripTest"
)

docker run --rm --network host --volume "$repository_root:/workspace" --workdir /workspace \
  --env ACTUAL_URL="http://127.0.0.1:$port" --env ACTUAL_PASSWORD="$password" \
  "$node_image" node scripts/actual-fixtures/check-file-import.mjs
