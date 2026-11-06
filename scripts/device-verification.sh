#!/usr/bin/env bash
set -uo pipefail

./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true \
  "-Pandroid.testInstrumentationRunnerArguments.liveApi=${LIVE_API:-false}" \
  "-Pandroid.testInstrumentationRunnerArguments.liveMiB=${LIVE_MIB:-64}" --console=plain
result=$?

# AGP normally uninstalls both APKs and deletes their files after testing. Keep them
# installed for this CI invocation so evidence can be copied before emulator shutdown.
mkdir -p app/build/reports/ui-validation app/build/reports/live-transfer
evidence_result=0
adb pull /sdcard/Android/data/app.quantashare.android.debug/files/ui-validation/. app/build/reports/ui-validation/ || evidence_result=1
if [ "${LIVE_API:-false}" = 'true' ]; then
  adb exec-out run-as app.quantashare.android.debug cat files/qa/live-result.json > app/build/reports/live-transfer/result.json || evidence_result=1
fi
if [ "$result" -eq 0 ] && [ "$evidence_result" -ne 0 ]; then
  echo '::error::Device tests passed, but required verification evidence could not be collected.'
  exit 1
fi
exit "$result"
