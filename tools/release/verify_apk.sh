#!/usr/bin/env bash
# 核对将要归档或上传的 APK；签名身份由各工作流独立校验。
set -euo pipefail

apk=$1
application_id=$2
version_name=$3
sdk_root="${ANDROID_HOME:-${ANDROID_SDK_ROOT:?缺少 Android SDK 根目录}}"
build_tools="$sdk_root/build-tools/37.0.0"

gradle_integer() {
  local value
  value="$(sed -n "s/^$1[[:space:]]*=[[:space:]]*//p" gradle.properties | tr -d '\r')"
  if [[ ! "$value" =~ ^[[:space:]]*\+?0*([1-9][0-9]*|0)[[:space:]]*$ ]]; then
    printf 'Gradle 数字属性无效：%s\n' "$1" >&2
    return 1
  fi
  printf '%s\n' "${BASH_REMATCH[1]}"
}

version_code="$(java --source 17 tools/release/VerifyVersionCode.java --print-current)"
min_sdk="$(gradle_integer MIN_SDK_VERSION)"
target_sdk="$(gradle_integer TARGET_SDK_VERSION)"
compile_sdk="$(gradle_integer COMPILE_SDK_VERSION)"
badging="$("$build_tools/aapt2" dump badging "$apk" | tr -d '\r')"
package_info="$(grep '^package:' <<< "$badging") "

if [[ "$package_info" != "package: name='$application_id' versionCode='$version_code' versionName='$version_name' "* ||
      "$package_info" != *" compileSdkVersion='$compile_sdk' "* ]]; then
  printf 'APK 包名、版本或编译 SDK 不匹配：%s\n%s\n' "$apk" "$package_info" >&2
  exit 1
fi

for field in "minSdkVersion:'$min_sdk'" "targetSdkVersion:'$target_sdk'"; do
  if ! grep -Fxq "$field" <<< "$badging"; then
    printf 'APK 缺少预期元数据：%s（%s）\n' "$field" "$apk" >&2
    exit 1
  fi
done
abis="$(unzip -Z1 "$apk" | awk -F/ '$1 == "lib" && NF == 3 && $3 ~ /[.]so$/ { print $2 }' | LC_ALL=C sort -u)"
if [[ "$abis" != $'arm64-v8a\nx86_64' ]]; then
  printf 'APK 原生库必须覆盖全部支持的 ABI（arm64-v8a、x86_64）：%s\n实际 ABI：\n%s\n' "$apk" "$abis" >&2
  exit 1
fi

"$build_tools/zipalign" -c -P 16 4 "$apk"
printf '已验证 APK 包名、版本、SDK、原生库 ABI（arm64-v8a、x86_64）和 ZIP 16 KB 对齐：%s\n' "$apk"
