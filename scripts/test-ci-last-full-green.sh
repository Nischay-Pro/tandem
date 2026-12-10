#!/usr/bin/env bash
set -euo pipefail

script="$(cd "$(dirname "$0")" && pwd)/ci-last-full-green.sh"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
mkdir -p "$work/bin" "$work/repo"
cat > "$work/bin/gh" <<'GH'
#!/usr/bin/env bash
case "$1" in
  run) cat "$FAKE_DIR/runs" ;;
  api)
    id="${2#*/runs/}"
    cat "$FAKE_DIR/gate-${id%%/*}" 2>/dev/null || true
    ;;
esac
GH
chmod +x "$work/bin/gh"
export PATH="$work/bin:$PATH" FAKE_DIR="$work" GITHUB_REPOSITORY=owner/repo

cd "$work/repo"
git init -q -b main
commit() {
  git -c user.name=ci -c user.email=ci@example.invalid commit -q --allow-empty -m "$1"
  git rev-parse HEAD
}
full="$(commit full)"
docs="$(commit docs)"
head="$(commit head)"
git checkout -q --detach "$full"
fork="$(commit fork)"
git checkout -q --detach "$head"

expect() {
  local actual
  actual="$(bash "$script" "$head")"
  if [[ "$actual" != "$1" ]]; then
    echo "expected '$1' for $2, got '$actual'" >&2
    exit 1
  fi
}

printf '3 %s\n2 %s\n1 %s\n' "$fork" "$docs" "$full" > "$work/runs"
echo success > "$work/gate-1"
echo success > "$work/gate-3"
expect "$full" "a docs-only run and a commit outside main"

rm "$work/gate-1"
expect "" "no full run"

: > "$work/runs"
expect "" "no successful run"
echo "ci-last-full-green: all cases pass"
