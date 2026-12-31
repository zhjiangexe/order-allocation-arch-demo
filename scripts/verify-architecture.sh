#!/usr/bin/env bash
# 架構規則與排版的快速檢查：pre-push hook（.githooks/pre-push）與 CI 共用這一支，不各自複製指令。
# 規則被擋住時的處理方式見 backend/archone-framework/architecture-rules/README.md 的「被規則擋住時」。

set -euo pipefail

REPOSITORY_ROOT="$(git rev-parse --show-toplevel)"

# 後端產生 UUID 一律用 IdGenerator.nextId()（UUIDv7），測試程式也一樣；BC-63 只看得到 bounded context 的正式程式。
# architecture-rules 裡故意違規的 fixture 與註解裡的說明不算。
if random_ids="$(git -C "$REPOSITORY_ROOT" grep --untracked -nE 'UUID\.randomUUID\(\)' -- \
    ':(glob)backend/**/*.java' ':(exclude)backend/archone-framework/architecture-rules' \
    | grep -vE '^[^:]+:[0-9]+:[[:space:]]*(\*|//)')"; then
    echo "不要呼叫 UUID.randomUUID()，改用 IdGenerator.nextId()（見 AGENTS.md 的 ID generation）：" >&2
    echo "$random_ids" >&2
    exit 1
fi

cd "$REPOSITORY_ROOT/backend"
./gradlew --console=plain spotlessCheck architectureTest "$@"
