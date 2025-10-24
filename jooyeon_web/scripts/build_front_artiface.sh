set -euo pipefail

TARGET="${1:-green}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
FRONT_DIR="$ROOT/jooyeon_front"
OUT_DIR="$ROOT/webroot/$TARGET"

echo "[1/3] Build FE artifact image"
docker build -f "$FRONT_DIR/Dockerfile.artifact" --target artifact \
  -t jooyeon-frontend:artifact "$FRONT_DIR"

echo "[2/3] Extract build to $OUT_DIR"
cid="$(docker create jooyeon-frontend:artifact)"
mkdir -p "$OUT_DIR"

rsync -a --delete <(docker cp "$cid":/static - | tar -tf - >/dev/null 2>&1 || true) /dev/null 2>/dev/null || true
docker cp "$cid":/static/. "$OUT_DIR"/
docker rm -f "$cid" >/dev/null

echo "[3/3] Quick check (local FS)"
test -f "$OUT_DIR/index.html" || { echo "index.html 누락"; exit 1; }
echo "OK: $TARGET 준비 완료 -> $OUT_DIR"
