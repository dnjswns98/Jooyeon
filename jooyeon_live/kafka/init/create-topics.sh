#!/usr/bin/env bash
set -euo pipefail

BOOT=${KAFKA_BOOTSTRAP:-kafka:9092}
KAFKA_BIN=${KAFKA_BIN:-/opt/bitnami/kafka/bin}

log(){ echo "[$(date +'%H:%M:%S')] $*"; }

log "[init] wait for broker at $BOOT ..."
UP=0
for i in {1..60}; do
  if "$KAFKA_BIN/kafka-broker-api-versions.sh" --bootstrap-server "$BOOT" >/dev/null 2>&1; then
    UP=1; break
  fi
  sleep 2
done
if [ "$UP" -ne 1 ]; then
  log "[init] ERROR: broker not ready after wait"
  exit 1
fi
log "[init] broker is up"

topic_exists() {
  "$KAFKA_BIN/kafka-topics.sh" --bootstrap-server "$BOOT" --describe --topic "$1" >/dev/null 2>&1
}

create_topic() {
  local topic=$1; shift
  if topic_exists "$topic"; then
    log "[init] exists: $topic (skip)"
    return 0
  fi
  log "[init] create: $topic"
  for attempt in {1..5}; do
    if "$KAFKA_BIN/kafka-topics.sh" --create --bootstrap-server "$BOOT" --topic "$topic" "$@"; then
      log "[init] created: $topic"
      return 0
    fi
    log "[init] WARN: create $topic failed (attempt $attempt), retry..."
    sleep 2
  done
  log "[init] ERROR: failed to create $topic"
  exit 1
}

# ✅ 체결 전용 토픽
create_topic ticks.trades.krw \
  --partitions 24 --replication-factor 1 \
  --config compression.type=lz4 \
  --config retention.ms=$((3*24*60*60*1000)) \
  --config segment.ms=$((6*60*60*1000)) \
  --config cleanup.policy=delete \
  --config min.cleanable.dirty.ratio=0.5

# ✅ 호가 전용 토픽
create_topic ticks.quotes.krw \
  --partitions 24 --replication-factor 1 \
  --config compression.type=lz4 \
  --config retention.ms=$((3*24*60*60*1000)) \
  --config segment.ms=$((6*60*60*1000)) \
  --config cleanup.policy=delete \
  --config min.cleanable.dirty.ratio=0.5

# ✅ 캔들 토픽 (compact+delete)
create_topic candles.krw \
  --partitions 48 --replication-factor 1 \
  --config compression.type=lz4 \
  --config cleanup.policy=compact,delete \
  --config min.cleanable.dirty.ratio=0.1 \
  --config segment.ms=$((6*60*60*1000)) \
  --config retention.ms=$((30*24*60*60*1000)) \
  --config delete.retention.ms=$((24*60*60*1000)) \
  --config min.compaction.lag.ms=$((10*60*1000))

create_topic new-orders \
  --partitions 3 --replication-factor 1 \
  --config compression.type=lz4 \
  --config retention.ms=$((7*24*60*60*1000)) \
  --config segment.ms=$((6*60*60*1000)) \
  --config cleanup.policy=delete \
  --config min.cleanable.dirty.ratio=0.5

create_topic order-executed \
  --partitions 3 --replication-factor 1 \
  --config compression.type=lz4 \
  --config retention.ms=$((7*24*60*60*1000)) \
  --config segment.ms=$((6*60*60*1000)) \
  --config cleanup.policy=delete \
  --config min.cleanable.dirty.ratio=0.5
log "[init] done"
