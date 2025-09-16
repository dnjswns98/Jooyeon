# ---- Build stage ------------------------------------------------------------
FROM gradle:8.8-jdk17 AS build
WORKDIR /app
COPY . .
# 캐시 최대화: 의존성 먼저 풀고, 소스 빌드
RUN gradle --no-daemon clean bootJar

# ---- Run stage --------------------------------------------------------------
FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
# healthcheck에서 wget 사용
RUN apt-get update && apt-get install -y --no-install-recommends wget && rm -rf /var/lib/apt/lists/*

ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75"
ENV SERVER_PORT=8080
EXPOSE 8080

COPY --from=build /app/build/libs/*.jar /app/app.jar

# Hadoop 설정/클라이언트 JAR는 compose에서 마운트
#   - /opt/conf  (HADOOP_CONF_DIR)
#   - /opt/hadoop-lib (HADOOP_CLASSPATH)
ENTRYPOINT ["java","-jar","/app/app.jar"]
