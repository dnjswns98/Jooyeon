#!/usr/bin/env bash
# ~/project/scripts/deploy_all.sh
# usage: ./scripts/deploy_all.sh [blue|green|toggle] [branch]
# default: toggle develop

set -euo pipefail

TARGET="${1:-toggle}"
BRANCH="${2:-develop}"

PROJECT_DIR="$HOME/project"
DOMAIN="j13d205.p.ssafy.io"               # Host 헤더/헬스체크용
COMPOSE_FILE="docker-compose.bluegreen.yml"

log(){ printf "\n\033[1m[%s]\033[0m %s\n" "$(date +%H:%M:%S)" "$*"; }

# 현재 활성 백엔드 색상 가져오기(업스트림 심볼릭 링크 기준)
current_color() {
  local link="$PROJECT_DIR/nginx/conf.d/upstream_active.conf"
  local tgt="green"
  if [ -L "$link" ]; then
    tgt="$(basename "$(readlink "$link")")" # e.g. ../upstreams/green.conf
    tgt="${tgt%.*}"                         # green.conf -> green
  fi
  printf "%s" "$tgt"
}

# 컨테이너 헬스 대기
wait_healthy() {
  local name="$1" timeout="${2:-60}" s=0
  while true; do
    local st
    st="$(docker inspect -f '{{.State.Health.Status}}' "$name" 2>/dev/null || true)"
    if [ "$st" = "healthy" ]; then return 0; fi
    if [ $s -ge $timeout ]; then
      echo "Timeout waiting for $name healthy (last=$st)"; return 1
    fi
    sleep 2; s=$((s+2))
  done
}

# ===== 시작 =====
log "작업 디렉토리 이동 -> $PROJECT_DIR"
cd "$PROJECT_DIR"

PREV_COLOR="$(current_color)"
if [ "$TARGET" = "toggle" ]; then
  TARGET=$([ "$PREV_COLOR" = "green" ] && echo blue || echo green)
fi
if ! echo "$TARGET" | grep -Eq '^(blue|green)$'; then
  echo "잘못된 TARGET: $TARGET"; exit 2
fi

log "Git 갱신: branch=$BRANCH"
git fetch origin "$BRANCH"
git reset --hard "origin/$BRANCH"

chmod +x scripts/*.sh

# --- 백엔드 빌드 ---
log "백엔드 이미지 빌드 (jooyeon-backend:latest)"
docker build -t jooyeon-backend:latest -f jooyeon_backend/Dockerfile jooyeon_backend

# 대상 백엔드 컨테이너 기동
log "대상 백엔드 컨테이너 up: backend_$TARGET"
docker compose -f "$COMPOSE_FILE" up -d --no-deps --force-recreate "backend_${TARGET}"

# 헬스체크 대기
log "backend_$TARGET health 대기"
wait_healthy "backend_${TARGET}" 90

# --- 프론트 빌드(아티팩트) ---
log "프론트 아티팩트 빌드 (frontend-artifact)"
docker build -f jooyeon_front/Dockerfile.artifact \
  --target artifact \
  -t jooyeon-frontend:artifact \
  jooyeon_front || exit 1

log "프론트 산출물 적재 -> webroot/$TARGET"
docker rm -f frontend-artifact 2>/dev/null || true
docker create --name frontend-artifact jooyeon-frontend:artifact >/dev/null
rm -rf "webroot/$TARGET/*" && mkdir -p "webroot/$TARGET"
docker cp frontend-artifact:/static/. "webroot/$TARGET/"
docker rm -f frontend-artifact >/dev/null

# --- 스위치 (백+프론트) ---
log "스위치 실행 -> $TARGET (이전: $PREV_COLOR)"
if ! bash scripts/switch_all.sh "$TARGET"; then
  echo "switch_all 실패 → 롤백 시도"
  bash scripts/switch_all.sh "$PREV_COLOR" || true
  exit 1
fi

# --- 최종 검증 ---
log "최종 검증 - 백엔드 업스트림"
UP_IP="$(docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}' "backend_${TARGET}")"
docker exec nginx sh -lc \
  "curl -sI -k -H 'Host: $DOMAIN' https://127.0.0.1/api/manage/health \
   | tr -d '\r' | grep -Ei '^(HTTP/|X-Upstream-)'" || {
  echo "백엔드 헬스 확인 실패 → 롤백"
  bash scripts/switch_all.sh "$PREV_COLOR" || true
  exit 1
}

log "최종 검증 - 프론트 200"
HTTP_CODE="$(docker exec nginx sh -lc "curl -s -k -o /dev/null -w '%{http_code}' -H 'Host: $DOMAIN' https://127.0.0.1/")"
if [ "$HTTP_CODE" != "200" ]; then
  echo "프론트 헬스 실패(code=$HTTP_CODE) → 롤백"
  bash scripts/switch_all.sh "$PREV_COLOR" || true
  exit 1
fi

log "이전 백엔드 컨테이너 down: backend_$PREV_COLOR"
docker compose -f "$COMPOSE_FILE" down "backend_${PREV_COLOR}"

log "✅ 완료: now=$TARGET (prev=$PREV_COLOR)"
