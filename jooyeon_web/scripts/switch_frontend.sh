set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WEBROOT="$ROOT/webroot"
COLOR="${1:-}"
if [[ ! "$COLOR" =~ ^(blue|green)$ ]]; then
  echo "Usage: $0 {blue|green}" >&2; exit 2
fi

mkdir -p "$WEBROOT"
(cd "$WEBROOT" && ln -sfnT "$COLOR" current)

TARGET_PATH="$(readlink "$WEBROOT/current")"
echo "frontend -> $COLOR  (current -> $TARGET_PATH)"

echo "[헬스체크] index"
CODE="$(docker exec nginx sh -lc \
  "curl -s -k -o /dev/null -w '%{http_code}' -H 'Host: j13d205.p.ssafy.io' https://127.0.0.1/")"
echo "index:${CODE}"
[[ "$CODE" == "200" ]] || { echo "프론트 index 응답이 200이 아님"; exit 1; }
