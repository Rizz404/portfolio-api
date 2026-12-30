# ---- Build stage ----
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

# ---- Runtime stage ----
FROM docker.io/library/eclipse-temurin:25-jre-alpine@sha256:69c2a26e9894016e274c880fa542956d005b3755f84db765145185e87405bd89 AS runtime

WORKDIR /app

RUN apk add --no-cache curl tzdata \
    && addgroup -S spring \
    && adduser -S -D -H -G spring spring

COPY --from=build /app/target/*.jar /app/app.jar

RUN chmod 0444 /app/app.jar

# Runs after the app files so application changes also refresh a stale cached upgrade.
RUN apk upgrade --no-cache

ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0" \
    APP_PORT=8080

USER spring:spring

RUN test "$(id -u)" != "0" \
    && test "$(id -g)" != "0" \
    && test -r /app/app.jar \
    && test ! -w /app/app.jar \
    && test ! -w /app

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
    CMD curl -fsS "http://127.0.0.1:${APP_PORT}/api/v1/actuator/health/core" || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -Dserver.port=\"$APP_PORT\" -jar /app/app.jar"]
