#!/usr/bin/env bash
set -uo pipefail

./gradlew :app:connectedDebugAndroidTest \
  "-Pandroid.testInstrumentationRunnerArguments.liveApi=${LIVE_API:-false}" \
  "-Pandroid.testInstrumentationRunnerArguments.liveMiB=${LIVE_MIB:-64}" --console=plain
result=$?

# Collect synthetic screenshots and live-transfer evidence before the emulator stops.
mkdir -p app/build/reports/ui-validation app/build/reports/live-transfer
adb pull /sdcard/Android/data/app.quantashare.android.debug/files/ui-validation/. app/build/reports/ui-validation/ || true
if [ "${LIVE_API:-false}" = 'true' ]; then
  adb exec-out run-as app.quantashare.android.debug cat files/qa/live-result.json > app/build/reports/live-transfer/result.json || true
fi
exit "$result"
