#!/usr/bin/env bash
# Prints every tracked shell script, NUL-separated: .sh files and files whose first line is a sh or bash shebang.
# Usage: shell-scripts.sh [REPO]   (defaults to this repository)
set -euo pipefail

cd "${1:-$(dirname "${BASH_SOURCE[0]}")/..}"
shebang='^#!(/usr/bin/env |/bin/|/usr/bin/)(ba|da|k)?sh( |$)'
git ls-files -z | while IFS= read -r -d '' file; do
  if [[ "$file" == *.sh ]]; then
    printf '%s\0' "$file"
  elif [[ -f "$file" ]]; then
    first=""
    IFS= read -r first < "$file" || true
    if [[ "$first" =~ $shebang ]]; then
      printf '%s\0' "$file"
    fi
  fi
done
