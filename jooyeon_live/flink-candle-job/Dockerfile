FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
COPY src ./src
RUN mvn -B -DskipTests package

FROM flink:2.0.0-scala_2.12-java17
WORKDIR /opt/flink/usrlib

# 도구
RUN set -eux; \
    apt-get update && apt-get install -y --no-install-recommends ca-certificates curl tar gzip && \
    rm -rf /var/lib/apt/lists/*

# 앱 JAR
COPY --from=build /build/target/candle-job.jar /opt/flink/usrlib/candle-job.jar

# ✅ HDFS 브릿지 + Hadoop 클라이언트 JAR을 /opt/flink/lib 로 직접 투입 (가장 확실)
ARG FLINK_VERSION=2.0.0
ARG HADOOP_VER=3.4.1
RUN set -eux; \
    curl -fsSL -o /opt/flink/lib/flink-hadoop-fs-${FLINK_VERSION}.jar \
      https://repo1.maven.org/maven2/org/apache/flink/flink-hadoop-fs/${FLINK_VERSION}/flink-hadoop-fs-${FLINK_VERSION}.jar; \
    curl -fsSL -o /tmp/hadoop-${HADOOP_VER}.tar.gz \
      https://downloads.apache.org/hadoop/common/hadoop-${HADOOP_VER}/hadoop-${HADOOP_VER}.tar.gz; \
    tar -C /tmp -xzf /tmp/hadoop-${HADOOP_VER}.tar.gz; \
    find /tmp/hadoop-${HADOOP_VER}/share/hadoop -type f -name "*.jar" \
      ! -name "slf4j-*.jar" \
      ! -name "log4j-slf4j-impl-*.jar" \
      -exec cp -f {} /opt/flink/lib/ \; ; \
    rm -rf /tmp/*

# Hadoop 설정 경로
ENV HADOOP_CONF_DIR=/opt/conf \
    KAFKA_BOOTSTRAP=kafka:9092 \
    HDFS_URI=hdfs://hdfs-name:9000 \
    EARLY_FIRING_MS=100 \
    ALLOWED_LATENESS_MS=2000

CMD ["bash","-lc","flink run -Dexecution.target=local -c com.example.candles.CandleJob /opt/flink/usrlib/candle-job.jar"]

