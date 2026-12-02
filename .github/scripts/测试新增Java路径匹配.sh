#!/usr/bin/env bash
set -euo pipefail

temporary_root="${XDG_CACHE_HOME:-$HOME/.cache}/openhub-ci"
mkdir -p "$temporary_root"
temporary_repository="$(mktemp -d "$temporary_root/java-paths.XXXXXX")"
trap 'rm -rf "$temporary_repository"' EXIT

git init --quiet -b main "$temporary_repository"
git -C "$temporary_repository" config user.name "OpenHub CI"
git -C "$temporary_repository" config user.email "openhub-ci@example.invalid"
mkdir -p \
  "$temporary_repository/app/src/main/java" \
  "$temporary_repository/app/src/main/java/example/nested" \
  "$temporary_repository/app/src/test/java" \
  "$temporary_repository/app/src/test/java/example/nested" \
  "$temporary_repository/其他目录"
printf '基线\n' > "$temporary_repository/README.md"
git -C "$temporary_repository" add README.md
git -C "$temporary_repository" commit --quiet -m "建立路径匹配基线"

touch \
  "$temporary_repository/app/src/main/java/Root.java" \
  "$temporary_repository/app/src/main/java/example/nested/Nested.java" \
  "$temporary_repository/app/src/test/java/TestRoot.java" \
  "$temporary_repository/app/src/test/java/example/nested/NestedTest.java" \
  "$temporary_repository/其他目录/Ignored.java"
git -C "$temporary_repository" add -A

actual="$(git -C "$temporary_repository" diff --cached --name-only --diff-filter=A HEAD -- \
  ':(glob)app/src/main/java/**/*.java' \
  ':(glob)app/src/test/java/**/*.java' | sort)"
expected="$(printf '%s\n' \
  'app/src/main/java/Root.java' \
  'app/src/main/java/example/nested/Nested.java' \
  'app/src/test/java/TestRoot.java' \
  'app/src/test/java/example/nested/NestedTest.java' | sort)"

if [[ "$actual" != "$expected" ]]; then
  echo "新增 Java 路径规则未同时匹配直属和嵌套源码文件。" >&2
  echo "预期：" >&2
  echo "$expected" >&2
  echo "实际：" >&2
  echo "$actual" >&2
  exit 1
fi

echo "新增 Java 源码路径规则：直属、嵌套及测试源码匹配通过。"
