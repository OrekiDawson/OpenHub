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
    if [[ "$process_id" =~ ^[0-9]+$ ]]; then
      printf '%s\n' "$process_id"
      return 0
    fi
    sleep 1
  done
  echo "应用 $application_id 未在 30 秒内保持运行。" >&2
  return 1
}

read_foreground() {
  local state line
  foreground=
  foreground_task=
  state="$(timeout --kill-after=1s 5s adb shell dumpsys activity activities)" || return
  line="$(awk '
    /topResumedActivity=ActivityRecord/ && !top {top=$0}
    /ResumedActivity: ActivityRecord/ && !resumed {resumed=$0}
    END {print (top ? top : resumed)}
  ' <<< "$state")" || return
  if [[ "$line" =~ ActivityRecord\{[^[:space:]]+[[:space:]]+u0[[:space:]]+([[:alnum:]_.]+/[^[:space:]}/]+)[[:space:]]+t([0-9]+)\} ]]; then
    foreground="${BASH_REMATCH[1]}"
    foreground_task="${BASH_REMATCH[2]}"
  fi
}

is_welcome_page() {
  [[ "$foreground" =~ ^com\.google\.android\.gms/(com\.google\.android\.gms)?\.setupservices\.CoverSheetWelcomeActivity$ ]]
}

dismiss_welcome_task() {
  local task="$foreground_task" tasks
  # 按任务 ID 关闭欢迎页，避免全局按键影响其他窗口。
  tasks="$(timeout --kill-after=1s 5s adb shell am stack list)" || return
  awk -v task="$task" '
    $1 == "taskId=" task ":" &&
    $2 ~ /^com\.google\.android\.gms\/(com\.google\.android\.gms)?\.setupservices\.CoverSheetWelcomeActivity$/ &&
    /userId=0 visible=true/ &&
    /topActivity=ComponentInfo\{com\.google\.android\.gms\/(com\.google\.android\.gms)?\.setupservices\.CoverSheetWelcomeActivity\}/ {found=1}
    END {exit !found}
  ' <<< "$tasks" || return
  timeout --kill-after=1s 5s adb shell am stack remove "$task" || return
  cover_dismissed=true
  echo "已关闭测试 AVD 的 Google Play 服务欢迎任务 $task。"
}

start_launcher() {
  timeout --kill-after=1s 35s adb shell am start -W -a android.intent.action.MAIN \
    -c android.intent.category.LAUNCHER -n "$launcher" | tr -d '\r'
}

wait_for_device
wait_for_boot

sdk_version="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
cpu_abi="$(adb shell getprop ro.product.cpu.abi | tr -d '\r')"
if [[ "$sdk_version" != 37 || "$cpu_abi" != x86_64 ||
      "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" != 1 ]]; then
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
  launcher="$(timeout --kill-after=1s 10s adb shell cmd package resolve-activity --brief \
    -a android.intent.action.MAIN -c android.intent.category.LAUNCHER "$application_id" \
    | tr -d '\r' | tail -n 1)"
  [[ "$launcher" == "$application_id/"* && "$launcher" != "$application_id/" ]]
  cover_dismissed=false
  launch_status=0
  launch="$(start_launcher)" || launch_status=$?
  printf '%s\n' "$launch"
  startup_pid=
  if [[ "$launch_status" == 124 || "$launch_status" == 137 ]] || grep -Fxq 'Status: timeout' <<< "$launch"; then
    if ! read_foreground || ! is_welcome_page; then
      collect_failure_diagnostics 1 "冷启动超时：未检测到已知欢迎页"
    fi
    startup_pid="$(wait_for_app_process)"
    dismiss_welcome_task || collect_failure_diagnostics 1 "冷启动超时：无法关闭欢迎任务"
    launch="$(start_launcher)"
    printf '%s\n' "$launch"
  else
    [[ "$launch_status" == 0 ]]
  fi
  grep -Fxq 'Status: ok' <<< "$launch"
  initial_pid="$(wait_for_app_process)"
  if [[ -n "$startup_pid" && "$startup_pid" != "$initial_pid" ]]; then
    collect_failure_diagnostics 1 "冷启动恢复：应用进程已变化"
  fi
  observed=0
  # 只有已识别的模拟器欢迎页可关闭一次。恢复后重新开始完整的观察窗口。
  while (( observed < 15 )); do
    process_id="$(timeout --kill-after=1s 5s adb shell pidof "$application_id" 2>/dev/null | tr -d '\r' || true)"
    if [[ "$process_id" != "$initial_pid" ]]; then
      echo "应用 $application_id 在启动观察期间退出或重启。" >&2
      collect_failure_diagnostics 1 "启动观察：应用进程消失或变化"
    fi
    if ! read_foreground; then
      echo "前台探测失败或超时，无法确认应用 $application_id 的前台状态。" >&2
      collect_failure_diagnostics 1 "启动观察：ADB 前台探测失败"
    fi
    if [[ "$cover_dismissed" == false ]] && is_welcome_page; then
      dismiss_welcome_task || collect_failure_diagnostics 1 "启动观察：无法关闭欢迎任务"
      observed=0
      sleep 2
      continue
    fi
    if [[ "${foreground%%/*}" != "$application_id" ]]; then
      echo "应用 $application_id 未保持为前台 Activity，实际为：$foreground" >&2
      collect_failure_diagnostics 1 "启动观察：应用未保持前台"
    fi
    observed=$((observed + 1))
    sleep 1
  done
  adb shell dumpsys activity activities | tail -n 80 > "$diagnostic_dir/Activity-$variant.txt"
  adb shell am force-stop "$application_id"
  if [[ "$variant" == normal ]]; then
    adb uninstall "$application_id"
  fi
done
