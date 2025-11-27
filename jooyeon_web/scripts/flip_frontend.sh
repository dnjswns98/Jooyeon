set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
CUR_LINK="$ROOT/webroot/current"
CUR="$(basename "$(readlink "$CUR_LINK")" || echo 'green')"
NEXT="blue"; [[ "$CUR" == "blue" ]] && NEXT="green"

echo "current=$CUR -> next=$NEXT"
bash "$ROOT/scripts/switch_frontend.sh" "$NEXT"
