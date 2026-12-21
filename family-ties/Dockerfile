# Multi-stage build for Family Ties application
# Stage 1: Build the application
FROM eclipse-temurin:25.0.5.1_2-jdk@sha256:a3004be8af9de358fb952d3535a3c3475d16d32430b9dff29f91a6fb8f9c8677 AS builder
WORKDIR /workspace

# Copy gradle wrapper and build files first (these change rarely)
COPY gradlew ./
COPY gradle ./gradle/
COPY settings.gradle ./
COPY gradle.properties ./
COPY versions.properties ./

# Copy only dependency-related files to leverage Docker cache for dependencies
COPY app/build.gradle ./app/
COPY app/lombok.config ./app/

# Download and cache dependencies in a separate layer
# This layer will be cached unless build files change
RUN chmod +x ./gradlew && ./gradlew :app:dependencies --no-daemon > /dev/null

# Now copy the source code (changes frequently)
COPY app/src ./app/src/

# Build the application (skip tests as they'll run separately)
# Dependencies are already cached from previous step
RUN ./gradlew :app:clean :app:bootJar -x test --no-daemon

# The jar under a fixed name: cp fails, and with it the build, when no jar has the expected name
RUN cp /workspace/app/build/libs/familyTies-*.jar /workspace/app.jar

# Stage 2: Runtime image
FROM eclipse-temurin:25.0.5.1_2-jre@sha256:daac5882d913911e9e6a8636545b89fa774963a97a2f18f57825d288246ff15a AS runtime
WORKDIR /app

# Install curl for health checks
RUN apt-get update && apt-get install -y curl && rm -rf /var/lib/apt/lists/*

# Create a non-root user
RUN groupadd -r familyties && useradd -r -g familyties familyties

# Copy the built jar from builder stage
COPY --from=builder /workspace/app.jar app.jar

# Change ownership
RUN chown -R familyties:familyties /app

# Switch to non-root user
USER familyties

# Expose port
EXPOSE 8080 8443

# Health check: plain HTTP on the server port; a stack that turns on TLS sets its own health check
HEALTHCHECK --interval=30s --timeout=3s --start-period=40s --retries=3 \
  CMD curl -f http://localhost:${SERVER_PORT:-8080}/actuator/health || exit 1

# Run the application
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
