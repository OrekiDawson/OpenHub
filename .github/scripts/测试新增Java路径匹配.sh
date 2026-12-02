#!/usr/bin/env bash
set -euo pipefail

repository_root="$(git rev-parse --show-toplevel)"
detector="$repository_root/.github/scripts/检测新增Java业务源码.sh"
temporary_root="${XDG_CACHE_HOME:-$HOME/.cache}/openhub-ci"
mkdir -p "$temporary_root"
temporary_repository="$(mktemp -d "$temporary_root/java-paths.XXXXXX")"
trap 'rm -rf "$temporary_repository"' EXIT

git init --quiet -b main "$temporary_repository"
git -C "$temporary_repository" config user.name "OpenHub CI"
git -C "$temporary_repository" config user.email "openhub-ci@example.invalid"
mkdir -p \
  "$temporary_repository/app/src/main/java/example/nested" \
  "$temporary_repository/app/src/test/java/example/nested" \
  "$temporary_repository/其他目录"
printf '基线\n' > "$temporary_repository/README.md"
git -C "$temporary_repository" add README.md
git -C "$temporary_repository" commit --quiet -m "建立路径匹配基线"
base_commit="$(git -C "$temporary_repository" rev-parse HEAD)"

touch \
  "$temporary_repository/app/src/main/java/Root.java" \
  "$temporary_repository/app/src/main/java/example/nested/Nested.java" \
  "$temporary_repository/app/src/test/java/TestRoot.java" \
  "$temporary_repository/app/src/test/java/example/nested/NestedTest.java"
git -C "$temporary_repository" add -A
git -C "$temporary_repository" commit --quiet -m "新增直属及嵌套 Java 文件"
java_commit="$(git -C "$temporary_repository" rev-parse HEAD)"

if output="$(cd "$temporary_repository" && bash "$detector" "$base_commit" "$java_commit" 2>&1)"; then
  echo "共享检测入口未能拦截提交中新增的 Java 文件。" >&2
  exit 1
fi

for expected_path in \
  app/src/main/java/Root.java \
  app/src/main/java/example/nested/Nested.java \
  app/src/test/java/TestRoot.java \
  app/src/test/java/example/nested/NestedTest.java; do
  if ! grep -Fqx "$expected_path" <<< "$output"; then
    echo "检测结果缺少预期路径：$expected_path" >&2
    echo "$output" >&2
    exit 1
  fi
done

git -C "$temporary_repository" switch --quiet --orphan non-java-only
printf '基线\n' > "$temporary_repository/README.md"
git -C "$temporary_repository" add README.md
git -C "$temporary_repository" commit --quiet -m "建立非 Java 测试基线"
non_java_base="$(git -C "$temporary_repository" rev-parse HEAD)"
touch \
  "$temporary_repository/其他目录/仅用于验证非Java过滤.kt" \
  "$temporary_repository/其他目录/不应拦截的Java文件.java"
git -C "$temporary_repository" add -A
git -C "$temporary_repository" commit --quiet -m "新增非 Java 文件"
non_java_head="$(git -C "$temporary_repository" rev-parse HEAD)"

(cd "$temporary_repository" && bash "$detector" "$non_java_base" "$non_java_head")
echo "共享检测入口：直属与嵌套 Java 文件被拦截，非 Java 文件被允许。"
