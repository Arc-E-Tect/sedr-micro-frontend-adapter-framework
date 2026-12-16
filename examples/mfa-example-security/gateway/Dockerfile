# Multi-stage build for the security example's API gateway
# Stage 1: Build the application
FROM eclipse-temurin:25-jdk AS builder
WORKDIR /workspace

# Copy the Gradle wrapper and build files first (these change rarely)
COPY gradlew settings.gradle build.gradle ./
COPY gradle/ ./gradle/

# Download and cache dependencies in a separate layer
RUN chmod +x ./gradlew && ./gradlew dependencies --no-daemon > /dev/null 2>&1 || true

# Now copy the source code (changes frequently)
COPY src ./src/

# Build the application (skip tests as they run separately)
RUN ./gradlew clean bootJar -x test --no-daemon

# Stage 2: Runtime image
FROM eclipse-temurin:25-jre AS runtime
WORKDIR /app

# Install curl for health checks
RUN apt-get update && apt-get install -y curl && rm -rf /var/lib/apt/lists/*

# Create a non-root user
RUN groupadd -r security-gateway && useradd -r -g security-gateway security-gateway

# Copy the built jar from builder stage
COPY --from=builder /workspace/build/libs/security-gateway-*-SNAPSHOT.jar app.jar

# Change ownership
RUN chown -R security-gateway:security-gateway /app

# Switch to non-root user
USER security-gateway

# Expose port
EXPOSE 8080

# Health check, on the management port
HEALTHCHECK --interval=30s --timeout=3s --start-period=40s --retries=3 \
  CMD curl -f http://localhost:9080/actuator/health || exit 1

# Run the gateway with mutual TLS to the MFA
ENTRYPOINT ["java", "-Dspring.profiles.active=mtls", "-jar", "/app/app.jar"]
