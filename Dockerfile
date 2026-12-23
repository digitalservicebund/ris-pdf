FROM eclipse-temurin:25-jdk@sha256:a3004be8af9de358fb952d3535a3c3475d16d32430b9dff29f91a6fb8f9c8677 AS builder
WORKDIR /backend

# Copy only build scripts first so dependency resolution is cached as a separate layer.
# This layer is only invalidated when build.gradle.kts or gradle wrapper changes,
# not on every source code change.
COPY build.gradle.kts settings.gradle.kts gradlew ./
COPY gradle/ ./gradle/
RUN chmod +x gradlew
RUN --mount=type=secret,id=GITHUB_ACTOR \
    --mount=type=secret,id=GITHUB_TOKEN \
    GITHUB_ACTOR=$(cat /run/secrets/GITHUB_ACTOR) \
    GITHUB_TOKEN=$(cat /run/secrets/GITHUB_TOKEN) \
    ./gradlew --no-daemon dependencies

COPY . /backend/
RUN --mount=type=secret,id=GITHUB_ACTOR \
    --mount=type=secret,id=GITHUB_TOKEN \
    GITHUB_ACTOR=$(cat /run/secrets/GITHUB_ACTOR) \
    GITHUB_TOKEN=$(cat /run/secrets/GITHUB_TOKEN) \
    ./gradlew assemble --no-daemon

FROM cgr.dev/chainguard/jre@sha256:20885a734ac602d6b4e688e2c78ab3086567e2c71c9703db0601f97005cc29c7

USER 65532

ENV spring.cloud.bootstrap.enabled=true

COPY --from=builder --chown=65532:65532 /backend/build/libs/ris-pdf-*.jar /app/app.jar

CMD ["-jar", "/app/app.jar"]
