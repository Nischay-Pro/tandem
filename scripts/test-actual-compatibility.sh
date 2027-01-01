#!/usr/bin/env bash
# Runs Tandem's direct-sync round trips against the pinned Actual server: budgets are seeded and encrypted with
# Actual's own client, then the Kotlin client edits them and checks Actual reads the same results back. OpenID sign-in
# runs against a fresh server of each supported release, since turning it on turns password sign-in off. The twin run
# plays the same offline edits with Actual's client and with Tandem, and checks both budgets end up the same.
# With --edge, everything runs against Actual's current development build instead, to see upstream changes early.
set -Eeuo pipefail

repository_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$repository_root"

actual_image="ghcr.io/actualbudget/actual:27.1.0@sha256:aba87f6e8ab3461654e1b634806fc46ff45358d39b27e00af8ba9a06c086ae89"
previous_actual_image="ghcr.io/actualbudget/actual:26.12.0@sha256:8d54b6672b0f006b24280899baa16feb84f68b4e79b14040aaaed4227ebe3316"
oldest_actual_image="ghcr.io/actualbudget/actual:26.11.0@sha256:06cf186569cf58d93e12659ff1a517b65b5b0ebee7050a3991d4bd8a1d398da6"
node_image="node:26.15.1-trixie-slim@sha256:a74d637856659a6f5bb7e8e815a0c9c0be1901711ae0d0279c1e8a53e8d0c27e"
openid_images=("$actual_image" "$previous_actual_image" "$oldest_actual_image")
if [ "${1:-}" = "--edge" ]; then
  actual_image="ghcr.io/actualbudget/actual:edge"
  openid_images=("$actual_image")
  docker pull --quiet "$actual_image"
  docker image inspect --format 'Testing {{index .RepoDigests 0}}, built {{.Created}}' "$actual_image"
fi
container="tandem-actual-compat-$$"
port="${ACTUAL_COMPAT_HOST_PORT:-27006}"
openid_containers=()
openid_urls=()
for i in "${!openid_images[@]}"; do
  openid_containers+=("$container-openid-$i")
  openid_urls+=("http://127.0.0.1:$((port + 1 + i))")
done
twin_containers=()
twin_urls=("http://127.0.0.1:$port")
for i in "${!openid_images[@]}"; do
  if [ "$i" -gt 0 ]; then
    twin_containers+=("$container-twin-$i")
    twin_urls+=("http://127.0.0.1:$((port + ${#openid_images[@]} + i))")
  fi
done
twin_volume="$container-twins"
twin_month="$(date -u +%Y-%m)"
password="compatibility-test-only-password"

dump_container_state() {
  local container="$1" stop_token
  stop_token="$(od -An -N16 -tx1 /dev/urandom | tr -d " \n")"
  echo "::group::Actual container state and logs: $container"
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
    for name in "$container" "${openid_containers[@]}" "${twin_containers[@]}"; do
      dump_container_state "$name"
    done
  fi
  docker rm --force "$container" "${openid_containers[@]}" "${twin_containers[@]}" >/dev/null 2>&1 || true
  docker volume rm --force "$twin_volume" >/dev/null 2>&1 || true
  exit "$status"
}
trap cleanup EXIT

start_main() {
  docker run --detach --name "$container" --publish "127.0.0.1:$port:5006" "$actual_image" >/dev/null
}
start_openid() {
  docker run --detach --name "${openid_containers[$1]}" --network host \
    --env ACTUAL_HOSTNAME=127.0.0.1 --env ACTUAL_PORT="${openid_urls[$1]##*:}" "${openid_images[$1]}" >/dev/null
}
start_twin() {
  docker run --detach --name "${twin_containers[$1]}" --publish "127.0.0.1:${twin_urls[$(($1 + 1))]##*:}:5006" \
    "${openid_images[$(($1 + 1))]}" >/dev/null
}

# Waits for a server to answer. One that exited on its own, as Actual does when its port is taken, is started again once.
wait_for_server() {
  local url="$1" name="$2" attempt
  shift 2
  for attempt in 1 2; do
    for _ in $(seq 1 60); do
      curl --silent --fail "$url/" >/dev/null && return 0
      [ "$(docker inspect --format '{{.State.Running}}' "$name")" = true ] || break
      sleep 2
    done
    if [ "$attempt" = 1 ] && [ "$(docker inspect --format '{{.State.Running}}' "$name")" != true ]; then
      echo "Actual server $name at $url exited, starting it again" >&2
      docker rm --force "$name" >/dev/null
      "$@"
    fi
  done
  echo "Actual server $name at $url did not come up" >&2
  return 1
}

start_main
for i in "${!openid_containers[@]}"; do start_openid "$i"; done
for i in "${!twin_containers[@]}"; do start_twin "$i"; done
servers=("${twin_urls[0]}|$container|start_main")
for i in "${!twin_containers[@]}"; do servers+=("${twin_urls[$((i + 1))]}|${twin_containers[$i]}|start_twin $i"); done
for i in "${!openid_containers[@]}"; do servers+=("${openid_urls[$i]}|${openid_containers[$i]}|start_openid $i"); done
for server in "${servers[@]}"; do
  IFS='|' read -r url name restart <<<"$server"
  read -ra command <<<"$restart"
  wait_for_server "$url" "$name" "${command[@]}"
  curl --silent --fail --header "Content-Type: application/json" \
    --data "{\"password\":\"$password\"}" "$url/account/bootstrap" >/dev/null
done

docker run --rm --network host --volume "$repository_root:/workspace" --workdir /workspace \
  --volume "$twin_volume:/twins" --env ACTUAL_TWIN_URLS="${twin_urls[*]}" \
  --env ACTUAL_TWIN_MONTH="$twin_month" \
  --env ACTUAL_URL="http://127.0.0.1:$port" --env ACTUAL_PASSWORD="$password" \
  "$node_image" sh -ec '
    if [ ! -d services/api/node_modules/@actual-app/api ]; then
      sh scripts/install-corepack.sh
      pnpm install --silent --frozen-lockfile --filter @tandem-for-actual/api
    fi
    node scripts/actual-fixtures/seed-parity.mjs
    node scripts/actual-fixtures/twin-run.mjs before /twins
    cd services/api && node scripts/encrypt-budget.ts
    node scripts/encrypt-budget.ts "Encrypted household, newer key"
    node scripts/rekey-budget.ts "Encrypted household" older
    node scripts/rekey-budget.ts "Encrypted household, newer key" newer
    node scripts/rekey-budget.ts "Encrypted household" expect-older
    node scripts/rekey-budget.ts "Encrypted household, newer key" expect-newer
  '

# A failed test still gets the twins compared, which says more about what went wrong.
tests_status=0
(
  cd mobile || exit
  ACTUAL_TEST_URL="http://127.0.0.1:$port" ACTUAL_TEST_PASSWORD="$password" \
    ACTUAL_OPENID_TEST_URLS="${openid_urls[*]}" ACTUAL_TWIN_URLS="${twin_urls[*]}" ACTUAL_TWIN_MONTH="$twin_month" ./gradlew \
    :api-client:jvmTest --rerun \
    --tests "*ActualEditsRoundTripTest" --tests "*ActualEncryptedRoundTripTest" \
    --tests "*ActualOpenIdRoundTripTest" --tests "*ConvergenceWithActualTest"
) || tests_status=$?

docker run --rm --network host --volume "$repository_root:/workspace" --workdir /workspace \
  --volume "$twin_volume:/twins" --env ACTUAL_TWIN_URLS="${twin_urls[*]}" --env ACTUAL_PASSWORD="$password" \
  --env ACTUAL_TWIN_MONTH="$twin_month" \
  "$node_image" node scripts/actual-fixtures/twin-run.mjs after /twins
if [ "$tests_status" -ne 0 ]; then
  exit "$tests_status"
fi

docker run --rm --network host --volume "$repository_root:/workspace" --workdir /workspace \
  --env ACTUAL_URL="http://127.0.0.1:$port" --env ACTUAL_PASSWORD="$password" \
  "$node_image" node scripts/actual-fixtures/check-file-import.mjs
