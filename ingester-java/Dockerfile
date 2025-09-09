# ---- Build stage ----
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
COPY src ./src
RUN mvn -B -DskipTests package

# ---- Runtime stage ----
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY --from=build /build/target/ingester.jar /app/app.jar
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
