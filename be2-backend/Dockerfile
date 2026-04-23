# ---- Stage 1: BUILD ----
FROM eclipse-temurin:21-jdk-noble AS build
WORKDIR /workspace

# Copy Gradle wrapper and dependency manifests first — layer cache
COPY gradlew .
COPY gradle ./gradle
RUN chmod +x gradlew
COPY build.gradle settings.gradle gradle.lockfile ./
RUN ./gradlew dependencies --no-daemon -q 2>/dev/null || true

# Copy source and build fat JAR
COPY src ./src
RUN ./gradlew bootJar --no-daemon -x test

# ---- Stage 2: RUN ----
FROM eclipse-temurin:21-jre-noble AS run
WORKDIR /app

# Non-root user for security
RUN groupadd -r appgroup && useradd -r -g appgroup appuser
USER appuser

COPY --from=build /workspace/build/libs/patient-api-0.0.1-SNAPSHOT.jar app.jar

EXPOSE 8080

# Secrets injected at runtime via docker run -e or Cloud Run env config — NEVER hardcoded
ENV JWT_SECRET=""
ENV GCP_PROJECT_ID=""
ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Djava.security.egd=file:/dev/./urandom"

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
