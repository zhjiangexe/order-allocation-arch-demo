#!/usr/bin/env bash
# 架構規則與排版的快速檢查：pre-push hook（.githooks/pre-push）與 CI 共用這一支，不各自複製指令。
# 規則被擋住時的處理方式見 backend/archone-framework/architecture-rules/README.md 的「被規則擋住時」。

set -euo pipefail

REPOSITORY_ROOT="$(git rev-parse --show-toplevel)"

cd "$REPOSITORY_ROOT/backend"
./gradlew --console=plain spotlessCheck architectureTest "$@"
