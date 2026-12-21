# Multi-stage build for the security example's API gateway
# Stage 1: Build the application
FROM eclipse-temurin:25.0.5.1_2-jdk@sha256:a3004be8af9de358fb952d3535a3c3475d16d32430b9dff29f91a6fb8f9c8677 AS builder
WORKDIR /workspace

# Copy the Gradle wrapper and build files first (these change rarely)
COPY gradlew settings.gradle build.gradle gradle.properties ./
COPY gradle/ ./gradle/

# Download and cache dependencies in a separate layer
RUN chmod +x ./gradlew && ./gradlew dependencies --no-daemon > /dev/null

# Now copy the source code (changes frequently)
COPY src ./src/

# Build the application (skip tests as they run separately)
RUN ./gradlew clean bootJar -x test --no-daemon

# The jar under a fixed name: cp fails, and with it the build, when no jar has the expected name
RUN cp /workspace/build/libs/security-gateway-*.jar /workspace/app.jar

# Stage 2: Runtime image
FROM eclipse-temurin:25.0.5.1_2-jre@sha256:daac5882d913911e9e6a8636545b89fa774963a97a2f18f57825d288246ff15a AS runtime
WORKDIR /app

# Install curl for health checks
RUN apt-get update && apt-get install -y curl && rm -rf /var/lib/apt/lists/*

# Create a non-root user
RUN groupadd -r security-gateway && useradd -r -g security-gateway security-gateway

# Copy the built jar from builder stage
COPY --from=builder /workspace/app.jar app.jar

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
