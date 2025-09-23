FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
COPY src ./src
RUN mvn -B -DskipTests package

RUN mvn clean compile && mvn -B -DskipTests package

FROM flink:2.0.0-scala_2.12-java17
WORKDIR /opt/flink/usrlib

# 도구
RUN set -eux; \
    apt-get update && apt-get install -y --no-install-recommends ca-certificates curl tar gzip && \
    rm -rf /var/lib/apt/lists/*

# 앱 JAR
COPY --from=build /build/target/order-matcher.jar /opt/flink/usrlib/order-matcher.jar

# Environment variables for order-matcher
ENV KAFKA_BOOTSTRAP_SERVERS=kafka:9092 \
    KAFKA_TRADE_TOPIC=ticks.trades.krw \
    KAFKA_EXECUTE_TOPIC=order-executed \
    KAFKA_GROUP_ID=order-matcher-consumer \
    REDIS_HOST=order_redis \
    REDIS_PORT=6379 \
    REDIS_PASSWORD=""

CMD ["bash","-lc","flink run -Dexecution.target=local -c com.ordermatcher.OrderMatcherJob /opt/flink/usrlib/order-matcher.jar"]