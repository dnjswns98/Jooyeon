# ---- Build stage ----
FROM gradle:8.5-jdk17-alpine AS build
WORKDIR /build
COPY build.gradle settings.gradle gradlew gradlew.bat ./
COPY gradle gradle
COPY src ./src
RUN gradle bootJar --no-daemon

# ---- Runtime stage ----
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY --from=build /build/build/libs/ingester.jar /app/app.jar
# 런타임 환경변수 예시 (compose에서 override)
ENV KAFKA_BOOTSTRAP=kafka:9092 \
    KAFKA_TOPIC_TRADES=ticks.trades.krw \
    KAFKA_TOPIC_QUOTES=ticks.quotes.krw \
    KIS_BASE_URL=https://openapi.koreainvestment.com:9443 \
    KIS_WS_URL=ws://ops.koreainvestment.com:21000 \
    KIS_SLOTS_PER_SESSION=41 \
    DB_BASE_URL=https://openapi.dbsec.co.kr:8443 \
    DB_WS_URL=wss://openapi.dbsec.co.kr:7070 \
    DB_SLOTS_PER_SESSION=50 \
    PLAN_INTERVAL_MS=2500
# 키 파일은 Docker secret로 주입 권장
CMD ["java","-XX:+UseZGC","-Xms256m","-Xmx512m","-jar","/app/app.jar"]
