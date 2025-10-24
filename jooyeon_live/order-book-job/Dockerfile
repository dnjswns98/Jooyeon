# Multi-stage build for optimization
FROM maven:3.9.4-eclipse-temurin-17 AS builder

WORKDIR /app

# Copy pom.xml first for better layer caching
COPY pom.xml .

# Copy source and build
COPY src ./src
RUN mvn clean package -DskipTests -B

# Runtime image - Flink 이미지 그대로 사용
FROM flink:1.18.1-scala_2.12-java17

# Switch to root for setup
USER root

# Create necessary directories
RUN mkdir -p /opt/flink/usrlib && \
    chown -R flink:flink /opt/flink/usrlib

# Copy the built JAR
COPY --from=builder --chown=flink:flink /app/target/order-book-job-1.0.0.jar /opt/flink/usrlib/

# Environment variables
ENV KAFKA_BOOTSTRAP_SERVERS=kafka:9092 \
    KAFKA_TOPIC=new-orders \
    KAFKA_GROUP_ID=order-book-consumer

# Switch back to flink user
USER flink

WORKDIR /opt/flink

# Default command
CMD ["bash","-lc","flink run -Dexecution.target=local -c com.orderbook.SimpleOrderJob /opt/flink/usrlib/order-book-job-1.0.0.jar"]