# Multi-stage build for Route-Mapping MFA application
# Stage 1: Build the application
FROM eclipse-temurin:25.0.5.1_2-jdk@sha256:a3004be8af9de358fb952d3535a3c3475d16d32430b9dff29f91a6fb8f9c8677 AS builder
# The build context is the repository root: the MFA builds against the framework
# in mfe-adapter through a Gradle composite build (see settings.gradle).
# examples/mfa-example-route-mapping/mfa/Dockerfile.dockerignore limits the context to what the build needs.
WORKDIR /workspace

# Copy the Gradle wrapper and build files first (these change rarely)
COPY mfe-adapter/settings.gradle mfe-adapter/build.gradle mfe-adapter/gradle.properties ./mfe-adapter/
COPY mfe-adapter/reference-app/build.gradle ./mfe-adapter/reference-app/
COPY examples/mfa-example-route-mapping/mfa/gradlew examples/mfa-example-route-mapping/mfa/settings.gradle examples/mfa-example-route-mapping/mfa/build.gradle examples/mfa-example-route-mapping/mfa/gradle.properties ./examples/mfa-example-route-mapping/mfa/
COPY examples/mfa-example-route-mapping/mfa/gradle/ ./examples/mfa-example-route-mapping/mfa/gradle/
WORKDIR /workspace/examples/mfa-example-route-mapping/mfa

# Download and cache dependencies in a separate layer
RUN chmod +x ./gradlew && ./gradlew dependencies --no-daemon > /dev/null

# Now copy the source code (changes frequently)
COPY mfe-adapter/src /workspace/mfe-adapter/src/
COPY mfe-adapter/reference-app/src /workspace/mfe-adapter/reference-app/src/
COPY examples/mfa-example-route-mapping/mfa/src ./src/

# Build the application (skip tests as they run separately)
RUN ./gradlew clean bootJar -x test --no-daemon

# The jar under a fixed name: cp fails, and with it the build, when no jar has the expected name
RUN cp /workspace/examples/mfa-example-route-mapping/mfa/build/libs/route-mapping-mfa-*.jar /workspace/app.jar

# Stage 2: Runtime image
FROM eclipse-temurin:25.0.5.1_2-jre@sha256:daac5882d913911e9e6a8636545b89fa774963a97a2f18f57825d288246ff15a AS runtime
WORKDIR /app

# Install curl for health checks
RUN apt-get update && apt-get install -y curl && rm -rf /var/lib/apt/lists/*

# Create a non-root user
RUN groupadd -r route-mapping-mfa && useradd -r -g route-mapping-mfa route-mapping-mfa

# Copy the built jar from builder stage
COPY --from=builder /workspace/app.jar app.jar

# Change ownership
RUN chown -R route-mapping-mfa:route-mapping-mfa /app

# Switch to non-root user
USER route-mapping-mfa

# Expose port
EXPOSE 8080

# Health check
HEALTHCHECK --interval=30s --timeout=3s --start-period=40s --retries=3 \
  CMD curl -f http://localhost:8080/actuator/health || exit 1

# Run the application with the route-mapping profile
ENTRYPOINT ["java", "-Dspring.profiles.active=route-mapping", "-jar", "/app/app.jar"]
