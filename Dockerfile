# --- Build: the dependencies have their own layer, so a change in the code doesn't download them again ---
FROM maven:3.10.2-amazoncorretto-27-alpine AS builder

WORKDIR /build

COPY pom.xml ./
RUN mvn -B -ntp dependency:go-offline

COPY src ./src
RUN mvn -B -ntp package -DskipTests \
    && cp target/*.jar application.jar \
    && java -Djarmode=tools -jar application.jar extract --layers --destination extracted

# --- Runtime ---
FROM eclipse-temurin:25-jre-alpine

RUN apk upgrade --no-cache \
    && addgroup -S appgroup && adduser -S appuser -G appgroup

WORKDIR /app

# From what changes the least to what changes the most
COPY --from=builder /build/extracted/dependencies/ ./
COPY --from=builder /build/extracted/spring-boot-loader/ ./
COPY --from=builder /build/extracted/snapshot-dependencies/ ./
COPY --from=builder /build/extracted/application/ ./

# Starts the application once, without a database, and saves the classes that it loads. With them ready, the container
# starts in a fraction of the time. The settings below only exist while this runs.
RUN SECRET_KEY=only-for-the-build CORS_ALLOWED_ORIGINS=http://localhost \
    java -XX:AOTCacheOutput=application.aot -XX:+UseSerialGC \
        -Dspring.context.exit=onRefresh \
        -Dspring.jpa.hibernate.ddl-auto=none \
        -Dspring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
        -Dspring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect \
        -jar application.jar \
    && test -s application.aot

USER appuser

ENV PORT=8080
EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=3s --start-period=60s CMD wget -qO- "http://127.0.0.1:$PORT/health" || exit 1

# More options can go in the JAVA_TOOL_OPTIONS variable
ENTRYPOINT ["java", "-XX:AOTCache=application.aot", "-XX:+UseSerialGC", "-XX:MaxRAMPercentage=70", "-XX:+ExitOnOutOfMemoryError", "-jar", "application.jar"]
