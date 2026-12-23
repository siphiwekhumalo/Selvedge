#!/usr/bin/env bash
# Runs Maven inside Docker, so no local JDK is needed. Usage: ./mvnd.sh verify
# Testcontainers reaches the host's Docker through the mounted socket.
set -euo pipefail
cd "$(dirname "$0")"
MSYS_NO_PATHCONV=1 exec docker run --rm \
  -v "$(pwd -W 2>/dev/null || pwd):/app" \
  -v selvedge-m2:/root/.m2 \
  -v /var/run/docker.sock:/var/run/docker.sock \
  -e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal \
  -e TESTCONTAINERS_RYUK_DISABLED=true \
  -w /app \
  maven:3.9-eclipse-temurin-21 mvn -B "$@"
