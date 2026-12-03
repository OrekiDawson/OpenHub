#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 2 ]]; then
  echo "用法：bash .github/scripts/检测新增Java业务源码.sh <基准提交> <待检查提交>" >&2
  exit 2
fi

base_commit="$1"
head_commit="$2"
additions="$(git diff --name-only --diff-filter=A "$base_commit...$head_commit" -- \
  ':(glob)app/src/main/java/**/*.java' \
  ':(glob)app/src/test/java/**/*.java')"

if [[ -n "$additions" ]]; then
  echo "禁止新增 Java 业务源码：" >&2
  echo "$additions" >&2
  exit 1
fi

echo "未检测到新增 Java 业务源码。"
