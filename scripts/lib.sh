# Sourced by the scripts beside it. Sets ROOT, loads project.env and defines the helpers they share.
ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
while IFS='=' read -r key value; do
  [[ $key =~ ^[A-Z][A-Z0-9_]*$ ]] || continue
  [[ -n ${!key+x} ]] || export "$key=$value"
done < "$ROOT/project.env"
unset key value
# one VM for every script; without Colima (CI) the local Docker
COLIMA_PROFILE=${COLIMA_PROFILE:-factory}
if command -v colima >/dev/null; then export DOCKER_HOST="unix://$HOME/.colima/$COLIMA_PROFILE/docker.sock"; fi

fail() { echo "FAIL: $*" >&2; exit 1; }
services() { for d in "$ROOT"/services/*/; do basename "$d"; done; }         # post-service
version_var() { tr 'a-z-' 'A-Z_' <<<"$1"; }                                  # post-service -> POST_SERVICE
image() { echo "ghcr.io/natsaros7/$PROJECT-$1"; }
