# Stage 1: Build
FROM maven:3.9.6-eclipse-temurin-21 AS builder
WORKDIR /app
COPY pom.xml .
COPY core/pom.xml core/
COPY security-lib/pom.xml security-lib/
COPY ai-engine/pom.xml ai-engine/
RUN mvn dependency:go-offline -pl core,security-lib,ai-engine -am -q
COPY core/src core/src
COPY security-lib/src security-lib/src
COPY ai-engine/src ai-engine/src
RUN mvn clean package -pl ai-engine -am -DskipTests -q

# Stage 2: Runtime
FROM eclipse-temurin:21-jre-alpine
LABEL service="ai-engine"
RUN addgroup -S appgroup && adduser -S appuser -G appgroup
WORKDIR /app
COPY --from=builder /app/ai-engine/target/ai-engine-*.jar app.jar
RUN chown appuser:appgroup app.jar
USER appuser
EXPOSE 8082
HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
    CMD wget -qO- http://localhost:8082/actuator/health || exit 1
ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]
