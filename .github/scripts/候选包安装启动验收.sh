#!/usr/bin/env bash
set -Eeuo pipefail

diagnostic_dir="${RUNNER_TEMP:?}/模拟器启动诊断"
application_id="${OPENHUB_APPLICATION_ID:?}"
mkdir -p "$diagnostic_dir"

collect_adb_diagnostic() {
  local status
  if timeout --kill-after=1s 5s adb "$@"; then
    return 0
  else
    status=$?
  fi
  printf 'ADB 诊断未完成（退出码 %s）：%s\n' "$status" "$*" >&2
  return 0
}

collect_failure_diagnostics() {
  local exit_code="$1"
  local failed_command="$2"
  local failed_variant="${variant:-未开始}"
  trap - ERR
  {
    echo "失败时间：$(date -u --iso-8601=seconds)"
    echo "退出码：$exit_code"
    echo "失败步骤：$failed_command"
    echo "候选变体：$failed_variant"
    echo "ADB 设备："
    collect_adb_diagnostic devices -l
    echo "Android 版本："
    collect_adb_diagnostic shell getprop ro.build.version.sdk
    echo "CPU ABI："
    collect_adb_diagnostic shell getprop ro.product.cpu.abi
    echo "数据分区空间："
    collect_adb_diagnostic shell df -h /data
    echo "Activity 状态："
    collect_adb_diagnostic shell dumpsys activity activities | tail -n 100
    echo "崩溃缓冲区："
    collect_adb_diagnostic logcat -b crash -d -v threadtime
    echo "最近日志："
    collect_adb_diagnostic logcat -d -v threadtime | tail -n 500
  } > "$diagnostic_dir/应用安装启动失败.txt" 2>&1 || true
  exit "$exit_code"
}
trap 'collect_failure_diagnostics "$?" "$BASH_COMMAND"' ERR
exec > >(tee -a "$diagnostic_dir/候选包安装启动日志.txt") 2>&1

wait_for_device() {
  local deadline=$((SECONDS + 60)) remaining state
  while (( SECONDS < deadline )); do
    remaining=$((deadline - SECONDS))
    (( remaining > 0 )) || break
    if state="$(timeout --kill-after=1s "${remaining}s" adb get-state 2>/dev/null)" && [[ "$state" == device ]]; then
      return 0
    fi
    sleep 1
  done
  echo "ADB 设备未在 60 秒内就绪。" >&2
  return 1
}

wait_for_boot() {
  local deadline=$((SECONDS + 120)) remaining boot_completed
  while (( SECONDS < deadline )); do
    remaining=$((deadline - SECONDS))
    (( remaining > 0 )) || break
    boot_completed="$(timeout --kill-after=1s "${remaining}s" adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
    if [[ "$boot_completed" == 1 ]]; then
      return 0
    fi
    sleep 2
  done
  echo "Android API 37 未在 120 秒内完成启动。" >&2
  return 1
}

wait_for_app_process() {
  local deadline=$((SECONDS + 30)) remaining process_id
  while (( SECONDS < deadline )); do
    remaining=$((deadline - SECONDS))
    (( remaining > 0 )) || break
    process_id="$(timeout --kill-after=1s "${remaining}s" adb shell pidof "$application_id" 2>/dev/null | tr -d '\r' || true)"
    if [[ "$process_id" =~ [0-9] ]]; then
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
  if ! timeout --kill-after=1s 10s adb shell df -h /data; then
    echo "警告：无法读取 /data 分区空间；继续执行 APK 安装验收。"
  fi
} | tee "$diagnostic_dir/ADB-设备就绪.txt"

for variant in normal fullName; do
  apk="$CANDIDATE_DIR/app-${variant}-release.apk"
  echo "安装并启动 $variant 候选 APK。"
  adb install -r "$apk"
  adb shell monkey -p "$application_id" 1
  wait_for_app_process
  # 观察窗口内持续确认进程仍运行且应用 Activity 保持在前台，避免瞬时 PID 被误判为启动成功。
  for attempt in {1..15}; do
    process_id="$(timeout --kill-after=1s 5s adb shell pidof "$application_id" 2>/dev/null | tr -d '\r' || true)"
    if [[ ! "$process_id" =~ [0-9] ]]; then
      echo "应用 $application_id 在启动观察期间退出。" >&2
      collect_failure_diagnostics 1 "启动观察：未找到应用进程"
    fi
    if ! activity_state="$(timeout --kill-after=1s 5s adb shell dumpsys activity activities 2>/dev/null)"; then
      echo "前台探测失败或超时，无法确认应用 $application_id 的前台状态。" >&2
      collect_failure_diagnostics 1 "启动观察：ADB 前台探测失败"
    fi
    activity_state="${activity_state//$'\r'/}"
    activity_is_foreground=false
    while IFS= read -r activity_line; do
      if [[ ! "$activity_line" =~ [Rr]esumedActivity ]]; then
        continue
      fi
      activity_component="$(grep -Eo '[[:alnum:]_.]+/[^[:space:]}/]+' <<< "$activity_line" | head -n 1 || true)"
      if [[ "${activity_component%%/*}" == "$application_id" ]]; then
        activity_is_foreground=true
        break
      fi
    done <<< "$activity_state"
    if [[ "$activity_is_foreground" != true ]]; then
      echo "应用 $application_id 未保持为前台 Activity。" >&2
      echo "前台 Activity 诊断：" >&2
      grep -Ei 'resumed|focused|ActivityRecord' <<< "$activity_state" | tail -n 40 >&2 || echo "系统未输出 Activity 状态记录。" >&2
      collect_failure_diagnostics 1 "启动观察：应用未保持前台"
    fi
    sleep 1
  done
  adb shell dumpsys activity activities | tail -n 80 > "$diagnostic_dir/Activity-$variant.txt"
  adb shell am force-stop "$application_id"
  if [[ "$variant" == normal ]]; then
    adb uninstall "$application_id"
  fi
done
