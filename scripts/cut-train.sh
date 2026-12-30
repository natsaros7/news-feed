#!/usr/bin/env bash
# Usage: cut-train.sh  -> creates releases/<YYYY.MM.N>/ from the released versions and prints its path.
set -euo pipefail
. "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
month=$(date -u +%Y.%m)
last=$(find "$ROOT/releases" -maxdepth 1 -type d -name "$month.*" | sed 's/.*\.//' | sort -n | tail -1)
dir="$ROOT/releases/$month.$(( ${last:-0} + 1 ))"
versions=$(for svc in $(services); do
  v=$(jq -er --arg k "services/$svc" '.[$k]' "$ROOT/.release-please-manifest.json") || fail "$svc is not in .release-please-manifest.json"
  [[ $v != 0.0.0 ]] || fail "$svc has no release yet"
  echo "$(version_var "$svc")=$v"
done)
mkdir "$dir"
cp "$ROOT/releases/compose.template.yml" "$dir/compose.yml"
cp "$ROOT/edge/nginx.conf" "$dir/nginx.conf"
{ echo "$versions"
  printf 'STAGE=\nCOMPOSE_PROFILES=\nEDGE_CONF=./nginx.conf\nOBS_DIR=../../observability\n'
  grep -E '^[A-Z_]+_PORT=' "$ROOT/project.env"; } > "$dir/train.env"
echo "$dir"
