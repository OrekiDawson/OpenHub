#!/usr/bin/env bash
# 核对将要归档或上传的 APK；签名身份由各工作流独立校验。
set -euo pipefail

apk=$1
application_id=$2
version_name=$3
sdk_root="${ANDROID_HOME:-${ANDROID_SDK_ROOT:?缺少 Android SDK 根目录}}"
build_tools="$sdk_root/build-tools/37.0.0"

gradle_value() {
  sed -n "s/^$1[[:space:]]*=[[:space:]]*//p" gradle.properties | tr -d '\r'
}

version_code="$(gradle_value VERSION_CODE)"
min_sdk="$(gradle_value MIN_SDK_VERSION)"
target_sdk="$(gradle_value TARGET_SDK_VERSION)"
compile_sdk="$(gradle_value COMPILE_SDK_VERSION)"
badging="$("$build_tools/aapt2" dump badging "$apk" | tr -d '\r')"
package_info="$(grep '^package:' <<< "$badging") "

if [[ "$package_info" != "package: name='$application_id' versionCode='$version_code' versionName='$version_name' "* ||
      "$package_info" != *" compileSdkVersion='$compile_sdk' "* ]]; then
  printf 'APK 包名、版本或编译 SDK 不匹配：%s\n%s\n' "$apk" "$package_info" >&2
  exit 1
fi

for field in "minSdkVersion:'$min_sdk'" "targetSdkVersion:'$target_sdk'" "native-code: 'arm64-v8a' 'x86_64'"; do
  if ! grep -Fxq "$field" <<< "$badging"; then
    printf 'APK 缺少预期元数据：%s（%s）\n' "$field" "$apk" >&2
    exit 1
  fi
done

"$build_tools/zipalign" -c -P 16 4 "$apk"
printf '已验证 APK 包名、版本、SDK、双 ABI 和 ZIP 16 KB 对齐：%s\n' "$apk"
