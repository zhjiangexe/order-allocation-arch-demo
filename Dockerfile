# syntax=docker/dockerfile:1.7

ARG JAVA_VERSION=25

FROM eclipse-temurin:${JAVA_VERSION}-jdk AS builder

WORKDIR /workspace/backend
COPY backend/ ./

RUN --mount=type=cache,target=/root/.gradle \
    chmod +x gradlew \
    && ./gradlew :deployments:monolith:bootJar --no-daemon

FROM eclipse-temurin:${JAVA_VERSION}-jre AS runtime

ARG APP_VERSION=local
ARG DEBIAN_FRONTEND=noninteractive

LABEL org.opencontainers.image.title="archone-monolith" \
      org.opencontainers.image.description="Archone modular monolith deployment" \
      org.opencontainers.image.version="${APP_VERSION}"

# upgrade 帶入基底映像檔發布後才修正的作業系統套件漏洞。
# pebble 是 Ubuntu 基底映像檔附的服務管理程式, 不屬於任何 apt 套件, upgrade 修不到它的漏洞; 本映像檔不使用, 直接移除。
RUN apt-get update \
    && apt-get upgrade --yes \
    && apt-get install --yes --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && rm -f /usr/bin/pebble \
    && groupadd --gid 10001 archone \
    && useradd --uid 10001 --gid archone --home-dir /app --create-home archone

WORKDIR /app
COPY --from=builder --chown=archone:archone \
    /workspace/backend/deployments/monolith/build/libs/archone-monolith.jar \
    /app/archone-monolith.jar

USER archone

ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70.0 -XX:+ExitOnOutOfMemoryError"

EXPOSE 8080 8081

HEALTHCHECK --interval=10s --timeout=5s --start-period=60s --retries=12 \
    CMD curl --fail --silent --show-error http://localhost:8081/actuator/health >/dev/null || exit 1

ENTRYPOINT ["java", "-jar", "/app/archone-monolith.jar"]
