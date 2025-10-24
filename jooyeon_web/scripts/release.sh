set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TARGET="${1:-}"

BACK_LINK="$ROOT/nginx/conf.d/upstream_active.conf"
CUR_BACK="$(basename "$(readlink "$BACK_LINK" 2>/dev/null || echo green.tpl)")"
CUR_BACK="${CUR_BACK%%.*}"
if [[ -z "$TARGET" ]]; then
  TARGET="$([[ "$CUR_BACK" == "green" ]] && echo blue || echo green)"
fi
[[ "$TARGET" =~ ^(blue|green)$ ]] || { echo "Usage: $0 [blue|green]"; exit 2; }

echo "== Release to $TARGET =="

echo "[1/3] Build backend"
bash "$ROOT/scripts/build_backend.sh"

echo "[2/3] Build frontend artifact -> $TARGET"
bash "$ROOT/scripts/build_front_artifact.sh" "$TARGET"

echo "[3/3] Start target backend & switch both"
docker compose -f "$ROOT/docker-compose.bluegreen.yml" up -d "backend_${TARGET}"

bash "$ROOT/scripts/switch_all.sh" "$TARGET"

echo "✅ Release 완료: $TARGET"

