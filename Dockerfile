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

FROM cgr.dev/chainguard/jre@sha256:7f59bf6e6fb86c86aa48637ccbcbb8a5d4ddc5859036ff60bc476ad38788c64a

USER 65532

ENV spring.cloud.bootstrap.enabled=true

COPY --from=builder --chown=65532:65532 /backend/build/libs/ris-pdf-*.jar /app/app.jar

CMD ["-jar", "/app/app.jar"]
