FROM eclipse-temurin:17-jdk-alpine AS build
WORKDIR /workspace

COPY gradlew ./
COPY gradle/wrapper/ ./gradle/wrapper/
COPY settings.gradle* build.gradle* ./

RUN chmod +x gradlew
RUN ./gradlew --no-daemon help

COPY src ./src
RUN rm -f ./src/main/resources/application.properties

RUN ./gradlew --no-daemon clean bootJar -x test

FROM eclipse-temurin:17-jre-alpine AS runtime
RUN addgroup -S app && adduser -S app -G app
USER app
WORKDIR /app
COPY --from=build /workspace/build/libs/*.jar /app/app.jar
EXPOSE 8080
ENTRYPOINT ["sh","-c","java $JAVA_OPTS -jar /app/app.jar"]
