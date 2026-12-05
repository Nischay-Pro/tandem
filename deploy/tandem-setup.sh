#!/usr/bin/env bash
set -euo pipefail

readonly repository="Nischay-Pro/tandem"
default_directory="$PWD/tandem"

if [[ -n "${TANDEM_INSTALL_DIRECTORY:-}" ]]; then
  install_directory="$TANDEM_INSTALL_DIRECTORY"
else
  read -r -p "Install folder [$default_directory]: " install_directory
  install_directory="${install_directory:-$default_directory}"
fi
case "$install_directory" in
  '~') install_directory="${HOME:?}" ;;
  '~/'*) install_directory="${HOME:?}/${install_directory#"~/"}" ;;
esac
mkdir -p "$install_directory"
install_directory="$(cd "$install_directory" && pwd)"

compose_file="$install_directory/docker-compose.yml"
environment_file="$install_directory/.env"
temporary_directory="$(mktemp -d)"
cleanup() { rm -rf -- "$temporary_directory"; }
trap cleanup EXIT

for command in curl docker openssl; do
  if ! command -v "$command" >/dev/null 2>&1; then
    printf 'Required command not found: %s\n' "$command" >&2
    exit 1
  fi
done
docker compose version >/dev/null

if [[ -n "${TANDEM_DEPLOY_BASE_URL:-}" ]]; then
  deploy_base_url="$TANDEM_DEPLOY_BASE_URL"
else
  deploy_ref="${TANDEM_DEPLOY_REF:-}"
  if [[ -z "$deploy_ref" ]]; then
    deploy_ref="$(curl --fail --silent --show-error --location --proto '=https' \
      "https://api.github.com/repos/$repository/releases?per_page=30" |
      grep -oE '"tag_name": *"[0-9]{4}\.[0-9]{1,2}\.[0-9]+"' | head -n 1 | cut -d '"' -f 4 || true)"
  fi
  if [[ ! "$deploy_ref" =~ ^[A-Za-z0-9][A-Za-z0-9._/-]*$ ]]; then
    printf 'Could not find the latest Tandem release. Set TANDEM_DEPLOY_REF to a release tag, such as 2026.12.1.\n' >&2
    exit 1
  fi
  deploy_base_url="https://raw.githubusercontent.com/$repository/$deploy_ref/deploy"
  printf 'Using the deployment files from Tandem %s.\n' "$deploy_ref"
fi
if [[ ! "$deploy_base_url" =~ ^https://[^[:space:]]+$ ]]; then
  printf 'TANDEM_DEPLOY_BASE_URL must start with https://.\n' >&2
  exit 1
fi
readonly deploy_base_url

for file in docker-compose.yml example.env configure-docker-nginx.sh; do
  curl --fail --silent --show-error --location --proto '=https' \
    "$deploy_base_url/$file" --output "$temporary_directory/$file"
  test -s "$temporary_directory/$file"
done
bash -n "$temporary_directory/configure-docker-nginx.sh"

if [[ -L "$compose_file" || ( -e "$compose_file" && ! -f "$compose_file" ) ]]; then
  printf 'Cannot replace %s because it is not a regular file.\n' "$compose_file" >&2
  exit 1
fi
if [[ -L "$environment_file" || ( -e "$environment_file" && ! -f "$environment_file" ) ]]; then
  printf 'Cannot use %s because it is not a regular file.\n' "$environment_file" >&2
  exit 1
fi

read_actual_server_url() {
  read -r -p 'Actual server URL reachable from the Tandem container, such as http://actual:5006: ' actual_server_url || actual_server_url=""
  if [[ ! "$actual_server_url" =~ ^https?://[^[:space:]/?#]+(/[^[:space:]?#]*)?$ ]]; then
    printf 'Enter the Actual server URL, starting with http:// or https://, without a query or fragment.\n' >&2
    exit 1
  fi
}

write_actual_server_url() {
  TANDEM_ACTUAL_SERVER_URL="$actual_server_url" awk '
    BEGIN { updated = 0 }
    index($0, "ACTUAL_SERVER_URL=") == 1 && !updated {
      print "ACTUAL_SERVER_URL=" ENVIRON["TANDEM_ACTUAL_SERVER_URL"]
      updated = 1
      next
    }
    { print }
    END { if (!updated) print "ACTUAL_SERVER_URL=" ENVIRON["TANDEM_ACTUAL_SERVER_URL"] }
  ' "$1" > "$temporary_directory/actual.env"
  chmod 600 "$temporary_directory/actual.env"
  mv -- "$temporary_directory/actual.env" "$1"
}

if [[ ! -e "$environment_file" ]]; then
  read -r -p 'Tandem API image tag [beta]: ' api_tag
  api_tag="${api_tag:-beta}"
  if [[ ! "$api_tag" =~ ^[A-Za-z0-9_][A-Za-z0-9_.-]{0,127}$ ]]; then
    printf 'Enter a Docker image tag, such as beta or latest-nightly.\n' >&2
    exit 1
  fi
  read_actual_server_url

  postgres_password="$(openssl rand -hex 32)"
  cp "$temporary_directory/example.env" "$temporary_directory/.env"
  sed -i \
    -e "s/^TANDEM_API_TAG=.*/TANDEM_API_TAG=$api_tag/" \
    -e "s/^POSTGRES_PASSWORD=.*/POSTGRES_PASSWORD=$postgres_password/" \
    "$temporary_directory/.env"
  umask 077
  write_actual_server_url "$temporary_directory/.env"
  mv "$temporary_directory/.env" "$environment_file"
elif [[ -z "$(awk 'index($0, "ACTUAL_SERVER_URL=") == 1 { print substr($0, 19); exit }' "$environment_file")" ]]; then
  read_actual_server_url
  write_actual_server_url "$environment_file"
  printf 'Set ACTUAL_SERVER_URL in the existing .env.\n'
else
  printf 'Keeping existing .env unchanged.\n'
fi

install -m 0644 "$temporary_directory/docker-compose.yml" "$compose_file"

network_name="$(awk -F= '$1 == "TANDEM_EDGE_NETWORK" { print $2; exit }' "$environment_file")"
network_name="${network_name:-tandem-edge}"
if [[ ! "$network_name" =~ ^[A-Za-z0-9][A-Za-z0-9_.-]*$ ]]; then
  printf 'TANDEM_EDGE_NETWORK must be a Docker network name: letters, digits, dots, dashes and underscores.\n' >&2
  exit 1
fi
if ! docker network inspect "$network_name" >/dev/null 2>&1; then
  docker network create "$network_name" >/dev/null
fi

if ! bash "$temporary_directory/configure-docker-nginx.sh" "$install_directory"; then
  printf 'Nginx could not be configured automatically. Review the reverse-proxy instructions before exposing Tandem.\n' >&2
fi

docker compose --project-directory "$install_directory" \
  --env-file "$environment_file" -f "$compose_file" config --quiet

printf '\nCreated %s and %s.\n' "$compose_file" "$environment_file"
printf 'Run:\n  cd %q\n  docker compose pull\n  docker compose down\n  docker compose up -d\n' "$install_directory"
