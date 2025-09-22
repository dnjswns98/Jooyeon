# Market Data Platform

통합된 실시간 주식 데이터 플랫폼입니다.

## 기능

- **📈 Data Ingester**: 한국투자증권, DB증권에서 실시간 주식 데이터 수집 → Kafka
- **📊 Candle API**: HDFS에서 캔들 데이터 조회 REST API 제공

## 실행 방법

### 로컬 실행
```bash
./gradlew bootRun
```

### Docker Compose 실행
```bash
# .env 파일에 다음 환경변수 추가 필요:
# MARKET_DATA_PLATFORM_HOST_PORT=8080

docker-compose -f docker-compose.dev.yml up market-data-platform
```

## API 엔드포인트

- **Health Check**: `GET http://localhost:8085/actuator/health`
- **Candle Cutoff**: `GET http://localhost:8085/stock/candles/cutoff`
- **Candle Stream**: `GET http://localhost:8085/stock/candles/stream?symbol=005930&tf=1m`
- **Candle Page**: `GET http://localhost:8085/stock/candles/page?symbol=005930&tf=1m&to=now&count=100`

## 환경변수 설정

### 필수 환경변수 (.env 파일)
```bash
# 기존 환경변수들 (변경 없음)
KAFKA_HOST_PORT=9092
REDIS_HOST_PORT=6379
HDFS_WEB_HOST_PORT=9870
# ... 기타 기존 설정들

# 새로 추가된 환경변수
MARKET_DATA_PLATFORM_HOST_PORT=8080  # 통합 플랫폼 포트
```

### Docker 환경변수
컨테이너 내부에서 사용되는 환경변수들은 `docker-compose.dev.yml`에 하드코딩되어 있습니다:

- `KAFKA_BOOTSTRAP=kafka:9092`
- `CANDLES_HDFS_URI=hdfs://hdfs-name:8020`
- `KIS_KEYS_JSON=/run/secrets/kis_keys.json`
- 등등...

## 포트 변경사항

- **기존**: 
  - ingester: 포트 없음 (백그라운드)
  - candle-api: 8085
- **통합 후**: 
  - market-data-platform: 8085 (Candle API + Ingester) - 기존 포트 유지

## 마이그레이션 가이드

1. 기존 `ingester`와 `candle-api` 서비스 → `market-data-platform` 하나로 통합
2. 포트 유지: `candle-api:8085` → `market-data-platform:8085` (기존 프론트엔드 호환)
3. 환경변수는 기존 `CANDLE_API_HOST_PORT`, `CANDLE_API_CONTAINER_PORT` 그대로 사용
