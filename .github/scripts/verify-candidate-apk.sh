#!/usr/bin/env bash
set -Eeuo pipefail

diagnostic_dir="${RUNNER_TEMP:?}/模拟器启动诊断"
application_id="${OPENHUB_APPLICATION_ID:?}"
mkdir -p "$diagnostic_dir"

collect_failure_diagnostics() {
  local exit_code="$1"
  local failed_command="$2"
  trap - ERR
  {
    echo "失败时间：$(date -u --iso-8601=seconds)"
    echo "退出码：$exit_code"
    echo "失败命令：$failed_command"
    echo "ADB 设备："
    adb devices -l
    echo "Android 版本："
    adb shell getprop ro.build.version.sdk
    echo "CPU ABI："
    adb shell getprop ro.product.cpu.abi
    echo "数据分区空间："
    adb shell df -h /data
    echo "Activity 状态："
    adb shell dumpsys activity activities | tail -n 100
    echo "最近日志："
    adb logcat -d -v threadtime | tail -n 500
  } > "$diagnostic_dir/应用安装启动失败.txt" 2>&1 || true
  exit "$exit_code"
}
trap 'collect_failure_diagnostics "$?" "$BASH_COMMAND"' ERR
exec > >(tee -a "$diagnostic_dir/候选包安装启动日志.txt") 2>&1

wait_for_device() {
  local attempt
  for attempt in {1..60}; do
    if [[ "$(adb get-state 2>/dev/null || true)" == device ]]; then
      adb wait-for-device
      return 0
    fi
    sleep 1
  done
  echo "ADB 设备未在 60 秒内就绪。" >&2
  return 1
}

wait_for_boot() {
  local attempt boot_completed
  for attempt in {1..60}; do
    boot_completed="$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
    if [[ "$boot_completed" == 1 ]]; then
      return 0
    fi
    sleep 2
  done
  echo "Android API 37 未在 120 秒内完成启动。" >&2
  return 1
}

wait_for_app_process() {
  local attempt
  for attempt in {1..30}; do
    if adb shell pidof "$application_id" | tr -d '\r' | grep -Eq '[0-9]'; then
      return 0
    fi
    sleep 1
  done
  echo "应用 $application_id 未在 30 秒内保持运行。" >&2
  return 1
}

wait_for_device
wait_for_boot

sdk_version="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
cpu_abi="$(adb shell getprop ro.product.cpu.abi | tr -d '\r')"
if [[ "$sdk_version" != 37 || "$cpu_abi" != x86_64 ]]; then
  echo "AVD 与验收基线不符：SDK=$sdk_version，ABI=$cpu_abi。" >&2
  exit 1
fi
{
  echo "Android API：$sdk_version"
  echo "CPU ABI：$cpu_abi"
  adb devices -l
  adb shell df -h /data
} | tee "$diagnostic_dir/ADB-设备就绪.txt"

for variant in normal fullName; do
  apk="$CANDIDATE_DIR/app-${variant}-release.apk"
  echo "安装并启动 $variant 候选 APK。"
  adb shell cat /proc/meminfo > "$diagnostic_dir/Guest-Memory-${variant}-before.txt"
  adb install -r "$apk"
  adb shell monkey -p "$application_id" 1
  wait_for_app_process
  adb shell cat /proc/meminfo > "$diagnostic_dir/Guest-Memory-${variant}-after.txt"
  adb shell dumpsys activity activities | tail -n 80 > "$diagnostic_dir/Activity-$variant.txt"
  adb shell am force-stop "$application_id"
  if [[ "$variant" == normal ]]; then
    adb uninstall "$application_id"
  fi
done
