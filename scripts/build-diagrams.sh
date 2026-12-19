#!/usr/bin/env bash
set -euo pipefail

D2_BIN="${D2_BIN:-d2}"
if ! command -v "$D2_BIN" >/dev/null 2>&1; then
  D2_BIN="$HOME/.local/bin/d2"
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DIAGRAM_DIR="$SCRIPT_DIR/../docs/images/diagrams"

for src in "$DIAGRAM_DIR"/*.d2; do
  base="${src%.d2}"
  "$D2_BIN" --layout=elk --theme=0 --pad=28 "$src" "${base}-light.svg"
  "$D2_BIN" --layout=elk --theme=200 --pad=28 "$src" "${base}-dark.svg"
done
