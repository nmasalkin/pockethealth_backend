FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]

# Jenkins has already run mvn verify on the agent.
FROM runtime AS prebuilt
COPY --chown=10001:10001 notification-service/target/notification-service.jar app.jar

FROM maven:3.9.9-eclipse-temurin-21 AS builder
WORKDIR /build
COPY pom.xml .
COPY core-service/pom.xml core-service/
COPY assistant-service/pom.xml assistant-service/
COPY notification-service/pom.xml notification-service/
COPY notification-service/src/main notification-service/src/main
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -pl notification-service -Dmaven.test.skip=true package

FROM runtime
COPY --from=builder --chown=10001:10001 /build/notification-service/target/notification-service.jar app.jar
