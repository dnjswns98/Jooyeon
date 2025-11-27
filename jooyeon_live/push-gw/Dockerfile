FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
COPY src ./src
RUN mvn -B -DskipTests package 

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY --from=build /build/target/app.jar /app/app.jar
ENV KAFKA_BOOTSTRAP=kafka:9092 \
    CANDLES_TOPIC=candles.krw \
    TRADES_TOPIC=ticks.trades.krw \
    QUOTES_TOPIC=ticks.quotes.krw \
    REDIS_HOST=redis \
    REDIS_PORT=6379 \
    HTTP_PORT=9000 \
    FLUSH_MS=15
EXPOSE 9000
CMD ["java","-Xms256m","-Xmx512m","-jar","/app/app.jar"]
