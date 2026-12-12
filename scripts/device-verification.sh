#!/usr/bin/env bash
set -uo pipefail

mkdir -p app/build/reports/ui-validation app/build/reports/live-transfer

# A boot-completed property alone does not establish that the UI is responsive.
# Keep compilation out of emulator startup and require the core services to settle.
# With -no-boot-anim, a never-started bootanim service can have an empty property.
# A failed property query still fails the readiness probe.
deadline=$((SECONDS + 180))
ready=0
while [ "$SECONDS" -lt "$deadline" ]; do
  if [ "$(timeout 10s adb shell getprop sys.boot_completed | tr -d '\r')" = '1' ] &&
     boot_animation="$(timeout 10s adb shell getprop init.svc.bootanim | tr -d '\r')" &&
     { [ "$boot_animation" = 'stopped' ] || [ -z "$boot_animation" ]; } &&
     timeout 10s adb shell pm path android | grep -q '^package:'; then
    ready=1
    break
  fi
  sleep 2
done
if [ "$ready" -ne 1 ]; then
  echo '::error::The emulator did not become ready within 180 seconds.'
  exit 1
fi

check_ui_health() {
  local phase="$1"
  local events="app/build/reports/ui-validation/system-events-$phase.txt"
  timeout 15s adb logcat -b events -d -v brief 'am_anr:I' 'am_crash:I' '*:S' > "$events" || return 1
  # Record all service failures. Gate on the app, system server and System UI;
  # unrelated headless-emulator services (such as Bluetooth) do not draw UI.
  if grep -Eq '(am_anr|am_crash).*[,](system|system_server|android|com\.android\.systemui|app\.quantashare\.android[^,]*),' "$events"; then
    timeout 15s adb shell dumpsys activity lastanr > "app/build/reports/ui-validation/last-anr-$phase.txt" || true
    timeout 15s adb exec-out screencap -p > "app/build/reports/ui-validation/system-failure-$phase.png" || true
    echo "::error::An app or Android UI crash/ANR invalidated the $phase device evidence."
    return 1
  fi
}
if ! check_ui_health before-tests; then exit 1; fi

./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true \
  "-Pandroid.testInstrumentationRunnerArguments.liveApi=${LIVE_API:-false}" \
  "-Pandroid.testInstrumentationRunnerArguments.liveMiB=${LIVE_MIB:-64}" \
  --no-daemon -Pkotlin.compiler.execution.strategy=in-process --console=plain
result=$?

# AGP normally uninstalls both APKs and deletes their files after testing. Keep them
# installed for this CI invocation so evidence can be copied before emulator shutdown.
evidence_result=0
check_ui_health after-tests || evidence_result=1
adb pull /sdcard/Android/data/app.quantashare.android.debug/files/ui-validation/. app/build/reports/ui-validation/ || evidence_result=1
if [ "${LIVE_API:-false}" = 'true' ]; then
  adb exec-out run-as app.quantashare.android.debug cat files/qa/live-result.json > app/build/reports/live-transfer/result.json || evidence_result=1
fi
if [ "$result" -eq 0 ] && [ "$evidence_result" -ne 0 ]; then
  echo '::error::Device tests passed, but required verification evidence could not be collected.'
  exit 1
fi
exit "$result"
