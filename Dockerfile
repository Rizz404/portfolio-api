# ---- Stage build ----
FROM docker.io/library/eclipse-temurin:25-jdk-alpine@sha256:22edbb1021420ae6e248519d1af07577742314d67d4c60fcbb2e285b7e47fa78 AS build

WORKDIR /app

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./

RUN --mount=type=cache,target=/root/.m2 \
    chmod +x mvnw && \
    ./mvnw dependency:go-offline -B

COPY src/ src/

RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw clean package -DskipTests -B

# ---- Stage runtime ----
FROM docker.io/library/eclipse-temurin:25-jre-alpine@sha256:69c2a26e9894016e274c880fa542956d005b3755f84db765145185e87405bd89 AS runtime

WORKDIR /app

RUN apk add --no-cache curl tzdata && \
    addgroup -S spring && adduser -S spring -G spring && \
    mkdir -p /app/logs && chown -R spring:spring /app/logs

COPY --from=build --chown=spring:spring /app/target/*.jar app.jar

# Runs after the app files so application changes also refresh a stale cached upgrade.
RUN apk upgrade --no-cache

USER spring:spring

ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0"
ENV APP_PORT=8080

EXPOSE ${APP_PORT}

HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
    CMD curl -f http://localhost:${APP_PORT}/api/v1/actuator/health/core || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -Dserver.port=$APP_PORT -jar app.jar"]
