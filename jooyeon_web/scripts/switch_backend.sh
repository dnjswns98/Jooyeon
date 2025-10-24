#!/usr/bin/env bash
set -euo pipefail

TARGET="${1:-}"
if [[ "$TARGET" != "blue" && "$TARGET" != "green" && "$TARGET" != "status" ]]; then
  echo "Usage: $0 {blue|green|status}"
  exit 1
fi

CONF_DIR="nginx/conf.d"
LINK="$CONF_DIR/upstream_active.conf"
TARGETS_DIR="$CONF_DIR/targets"
NGINX_CONTAINER="nginx"
HOST_HEADER="j13d205.p.ssafy.io"

current_ip() {
  local svc="$1"
  docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' "$svc"
}

health() {
  local svc="$1"
  docker inspect -f '{{.State.Health.Status}}' "$svc" 2>/dev/null || echo "unknown"
}

if [[ "$TARGET" == "status" ]]; then
  echo "== Symlink =="
  ls -l "$LINK" || true
  echo "== Nginx upstream block (effective) =="
  docker exec "$NGINX_CONTAINER" sh -lc "nginx -T 2>/dev/null | sed -n '/upstream backend_active {/,/}/p'"
  echo "== Probe via Nginx =="
  docker exec "$NGINX_CONTAINER" sh -lc \
    "curl -sI -k -H 'Host: $HOST_HEADER' https://127.0.0.1/api/manage/health | tr -d '\r' | grep -iE '^(HTTP/|X-Upstream-)' || true"
  exit 0
fi

SERVICE="backend_${TARGET}"

# 0) 컨테이너 확인
if ! docker ps --format '{{.Names}}' | grep -qx "$SERVICE"; then
  echo "Container $SERVICE not running. Try: docker compose up -d $SERVICE"
  exit 1
fi

# 1) 헬스체크(컨테이너 자체 상태)
if [[ "$(health "$SERVICE")" != "healthy" ]]; then
  echo "Container $SERVICE is not healthy. Aborting switch."
  exit 1
fi

# 2) 심링크 스위치 (conf.d 내부만 가리킴)
ln -sfn "targets/${TARGET}.tpl" "$LINK"

# 3) Nginx 테스트 & 리로드
docker exec "$NGINX_CONTAINER" nginx -t
docker exec "$NGINX_CONTAINER" nginx -s reload

# 4) 검증(응답 헤더의 upstream IP가 타깃 컨테이너 IP인지)
IP="$(current_ip "$SERVICE")"
echo "Expected upstream IP: $IP"
docker exec "$NGINX_CONTAINER" sh -lc \
  "curl -sI -k -H 'Host: $HOST_HEADER' https://127.0.0.1/api/manage/health \
   | tr -d '\r' | grep -iE '^(HTTP/|X-Upstream-)' || true"
echo "Done."
