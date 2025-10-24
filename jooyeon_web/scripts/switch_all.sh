#!/usr/bin/env bash
set -euo pipefail

DOMAIN="j13d205.p.ssafy.io"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
BACK_LINK="$ROOT/nginx/conf.d/upstream_active.conf"
FRONT_LINK="$ROOT/webroot/current"

_norm () {                # green.conf | green.tpl -> green
  local n="$1"; n="${n##*/}"; n="${n%%.*}"; echo "$n";
}
_color_from_backlink () { # 링크 대상 파일명에서 색 추출
  local t; t="$(readlink "$BACK_LINK" || true)"; [[ -n "$t" ]] && _norm "$t" || echo "";
}
_color_from_frontlink () {
  local t; t="$(readlink "$FRONT_LINK" 2>/dev/null || true)"; [[ -n "$t" ]] && _norm "$t" || echo "";
}

echo "== switch_all (backend + frontend) =="
CUR_BACK="$(_color_from_backlink)"
CUR_FRONT="$(_color_from_frontlink)"
TARGET="${1:-}"

if [[ -z "$TARGET" ]]; then
  TARGET="$([[ "$CUR_BACK" == "green" ]] && echo blue || echo green)"
fi
if [[ ! "$TARGET" =~ ^(blue|green)$ ]]; then
  echo "Usage: $0 [blue|green]" >&2; exit 2
fi

PREV_BACK="$(_norm "${CUR_BACK:-green}")"
PREV_FRONT="$(_norm "${CUR_FRONT:-$CUR_BACK}")"

echo "current: backend=${CUR_BACK:-unknown}, frontend=${CUR_FRONT:-unknown}"
echo "target : $TARGET"
echo

echo "[1/4] Switch backend -> $TARGET"
bash "$ROOT/scripts/switch_backend.sh" "$TARGET"

echo "[2/4] Switch frontend -> $TARGET"
bash "$ROOT/scripts/switch_frontend.sh" "$TARGET"

echo "[3/4] Verify both sides"
EXP_IP="$(docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' "backend_${TARGET}" || true)"
if [[ -z "$EXP_IP" ]]; then echo "!! backend_${TARGET} IP 조회 실패"; ROLLBACK=1; fi

UP_ADDR="$(docker exec nginx sh -lc \
  "curl -sI -k -H 'Host: $DOMAIN' https://127.0.0.1/api/manage/health \
   | tr -d '\r' | awk -F': ' '/^x-upstream-addr:/ {print \$2}'")"
[[ "$UP_ADDR" == "${EXP_IP}:8080" ]] && echo "OK backend upstream -> $UP_ADDR" || { echo "!! Upstream mismatch: $UP_ADDR != ${EXP_IP}:8080"; ROLLBACK=1; }

INDEX_CODE="$(docker exec nginx sh -lc \
  "curl -s -k -o /dev/null -w '%{http_code}' -H 'Host: $DOMAIN' https://127.0.0.1/")"
[[ "$INDEX_CODE" == "200" ]] && echo "OK frontend index -> 200" || { echo "!! Frontend index HTTP $INDEX_CODE"; ROLLBACK=1; }

if [[ "${ROLLBACK:-0}" -eq 1 ]]; then
  echo; echo ">> ERROR detected. Rolling back to backend=$PREV_BACK, frontend=$PREV_FRONT"
  bash "$ROOT/scripts/switch_backend.sh" "$PREV_BACK" || true
  bash "$ROOT/scripts/switch_frontend.sh" "$PREV_FRONT" || true
  echo "Rolled back."; exit 1
fi

echo "[4/4] Update redis active:color -> $TARGET"
docker exec redis redis-cli -a "$REDIS_PASSWORD" set active:color "$TARGET"

echo; echo "✅ All good. Backend & Frontend now on '$TARGET'"
