#!/usr/bin/env bash

device_is_ready() {
  local boot_completed animation_state animation_disabled
  boot_completed=$(timeout 10s adb shell getprop sys.boot_completed | tr -d '\r') || return 1
  [ "$boot_completed" = '1' ] || return 1
  animation_state=$(timeout 10s adb shell getprop init.svc.bootanim | tr -d '\r') || return 1
  if [ "$animation_state" != 'stopped' ]; then
    # -no-boot-anim can leave the service unset because it never starts.
    # An empty state alone is insufficient: require the explicit emulator flag.
    [ -z "$animation_state" ] || return 1
    animation_disabled=$(timeout 10s adb shell getprop debug.sf.nobootanimation | tr -d '\r') || return 1
    [ "$animation_disabled" = '1' ] || return 1
  fi
  timeout 10s adb shell pm path android | grep -q '^package:'
}
