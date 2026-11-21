#!/usr/bin/env bash
set -euo pipefail
source "$(dirname -- "${BASH_SOURCE[0]}")/device-readiness.sh"

# Invoke the actual readiness function against synthetic adb replies.
timeout() { [ "$1" = '10s' ]; shift; "$@"; }
adb() {
  case "$*" in
    'shell getprop sys.boot_completed')
      [ "$fixture_query_failure" != 'boot' ] || return 2
      printf '%s\r\n' "$fixture_boot_state" ;;
    'shell getprop init.svc.bootanim')
      [ "$fixture_query_failure" != 'animation' ] || return 2
      printf '%s\r\n' "$fixture_animation_state" ;;
    'shell getprop debug.sf.nobootanimation')
      [ "$fixture_query_failure" != 'disabled' ] || return 2
      printf '%s\r\n' "$fixture_disabled_state" ;;
    'shell pm path android')
      if [ "$fixture_package_ready" = '1' ]; then printf 'package:/system/framework/framework-res.apk\r\n'; fi
      [ "$fixture_query_failure" != 'package' ] || return 2 ;;
    *) return 99 ;;
  esac
}
check_case() {
  local label="$1" expected="$2" result
  fixture_boot_state="$3" fixture_animation_state="$4" fixture_disabled_state="$5" fixture_package_ready="$6" fixture_query_failure="${7:-}"
  if device_is_ready; then result='ready'; else result='waiting'; fi
  if [ "$result" != "$expected" ]; then
    printf 'FAIL %s: expected %s, got %s\n' "$label" "$expected" "$result" >&2
    exit 1
  fi
  printf 'PASS %s\n' "$label"
}
check_case 'completed normal animation' ready 1 stopped 0 1
check_case 'disabled animation never started' ready 1 '' 1 1
check_case 'empty animation without disabled flag' waiting 1 '' 0 1
check_case 'empty animation with missing disabled flag' waiting 1 '' '' 1
check_case 'running animation even with disabled flag' waiting 1 running 1 1
check_case 'boot still incomplete' waiting 0 '' 1 1
check_case 'package manager not ready' waiting 1 '' 1 0
check_case 'failed boot query' waiting 1 stopped 0 1 boot
check_case 'failed animation query' waiting 1 '' 1 1 animation
check_case 'failed disabled-animation query' waiting 1 '' 1 1 disabled
check_case 'failed package query with partial output' waiting 1 '' 1 1 package
