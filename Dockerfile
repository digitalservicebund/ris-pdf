FROM eclipse-temurin:25-jdk@sha256:eb239215d8ac266fa3bee3a79b24274dcfb53ce7e762d24d2147685435b1aaec AS builder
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

FROM cgr.dev/chainguard/jre@sha256:5c21a9bb5f893590ca0fc3cd9d14d518466695d2ee037d058f2be64d809820e6

USER 65532

ENV spring.cloud.bootstrap.enabled=true

COPY --from=builder --chown=65532:65532 /backend/build/libs/ris-pdf-*.jar /app/app.jar

CMD ["-jar", "/app/app.jar"]
