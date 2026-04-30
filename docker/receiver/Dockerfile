# Stage 1: Build
FROM maven:3.9.6-eclipse-temurin-21 AS builder
WORKDIR /app
COPY pom.xml .
COPY core/pom.xml core/
COPY security-lib/pom.xml security-lib/
COPY sender-service/pom.xml sender-service/
COPY receiver-service/pom.xml receiver-service/
COPY ai-engine/pom.xml ai-engine/
RUN mvn dependency:go-offline -pl core,security-lib,receiver-service -am -q
COPY core/src core/src
COPY security-lib/src security-lib/src
COPY receiver-service/src receiver-service/src
RUN mvn clean package -pl receiver-service -am -DskipTests -q

# Stage 2: Runtime
FROM eclipse-temurin:21-jre-alpine
LABEL service="receiver-service"
RUN addgroup -S appgroup && adduser -S appuser -G appgroup
RUN mkdir -p /tmp/file-transfer/chunks /tmp/file-transfer/storage && \
    chown -R appuser:appgroup /tmp/file-transfer
WORKDIR /app
COPY --from=builder /app/receiver-service/target/receiver-service-*.jar app.jar
RUN chown appuser:appgroup app.jar
USER appuser
EXPOSE 8081
HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
    CMD wget -qO- http://localhost:8081/actuator/health || exit 1
ENTRYPOINT ["java", \
    "-XX:+UseContainerSupport", \
    "-XX:MaxRAMPercentage=75.0", \
    "-XX:+UseG1GC", \
    "-Djava.security.egd=file:/dev/./urandom", \
    "-jar", "app.jar"]
