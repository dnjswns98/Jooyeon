# syntax=docker/dockerfile:1.6

FROM eclipse-temurin:17-jdk-alpine AS build
WORKDIR /workspace

COPY gradlew ./
COPY gradle/wrapper/ ./gradle/wrapper/
COPY settings.gradle* build.gradle* ./

RUN chmod +x gradlew

RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew --no-daemon help

COPY src ./src

RUN --mount=type=cache,target=/root/.gradle \
    ./gradlew --no-daemon bootJar -x test \

FROM eclipse-temurin:17-jre-alpine AS runtime
RUN addgroup -S app && adduser -S app -G app
USER app
WORKDIR /app
COPY --from=build /workspace/build/libs/*.jar /app/app.jar
EXPOSE 8080
ENTRYPOINT ["sh","-c","java $JAVA_OPTS -jar /app/app.jar"]
