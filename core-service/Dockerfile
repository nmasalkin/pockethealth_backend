FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

# Jenkins has already run mvn verify on the agent.
FROM runtime AS prebuilt
COPY --chown=10001:10001 core-service/target/core-service.jar app.jar

FROM maven:3.9.9-eclipse-temurin-21 AS builder
WORKDIR /build
COPY pom.xml .
COPY core-service/pom.xml core-service/
COPY assistant-service/pom.xml assistant-service/
COPY notification-service/pom.xml notification-service/
COPY core-service/src/main core-service/src/main
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -pl core-service -Dmaven.test.skip=true package

FROM runtime
COPY --from=builder --chown=10001:10001 /build/core-service/target/core-service.jar app.jar
