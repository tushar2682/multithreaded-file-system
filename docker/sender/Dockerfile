# Stage 1: Build
FROM maven:3.9.6-eclipse-temurin-21 AS builder
WORKDIR /app

# Copy parent POM and module POMs first (layer caching)
COPY pom.xml .
COPY core/pom.xml core/
COPY security-lib/pom.xml security-lib/
COPY sender-service/pom.xml sender-service/
COPY receiver-service/pom.xml receiver-service/
COPY ai-engine/pom.xml ai-engine/

# Download dependencies (cached layer)
RUN mvn dependency:go-offline -pl core,security-lib,sender-service -am -q

# Copy source
COPY core/src core/src
COPY security-lib/src security-lib/src
COPY sender-service/src sender-service/src

# Build
RUN mvn clean package -pl sender-service -am -DskipTests -q

# Stage 2: Runtime (minimal JRE)
FROM eclipse-temurin:21-jre-alpine
LABEL maintainer="enterprise-file-transfer"
LABEL service="sender-service"

RUN addgroup -S appgroup && adduser -S appuser -G appgroup
WORKDIR /app
RUN chown appuser:appgroup /app

COPY --from=builder /app/sender-service/target/sender-service-*.jar app.jar
RUN chown appuser:appgroup app.jar

USER appuser

EXPOSE 8080

# Health check
HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
    CMD wget -qO- http://localhost:8080/actuator/health || exit 1

ENTRYPOINT ["java", \
    "-XX:+UseContainerSupport", \
    "-XX:MaxRAMPercentage=75.0", \
    "-XX:+UseG1GC", \
    "-Djava.security.egd=file:/dev/./urandom", \
    "-jar", "app.jar"]
