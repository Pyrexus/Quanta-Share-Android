# Build and release

Use JDK 17 and Android SDK platform 36. The Gradle wrapper downloads Gradle 9.3.1 and verifies its SHA-256 checksum. Android Studio can open the repository directly.

On Windows, put the SDK path in an ignored `local.properties` file, for example `sdk.dir=C\:\\Users\\you\\AppData\\Local\\Android\\Sdk`. On Linux/macOS, set `ANDROID_HOME` or use `local.properties`.

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:lintRelease :app:assembleDebug
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`. Release APK: `app/build/outputs/apk/release/app-release.apk`. App bundle: `app/build/outputs/bundle/release/app-release.aab`.

## Existing signing identity

Preserve the existing ignored `.signing` directory. Updates to the released app need the same key. `scripts/new-signing-key.ps1` creates a key only for a new installation identity and refuses to replace existing signing files. Keep a secure independent backup of the original release key and passwords.

The Gradle build reads `QS_KEYSTORE_FILE`, `QS_KEYSTORE_PASSWORD`, `QS_KEY_ALIAS`, and `QS_KEY_PASSWORD` from the environment or ignored `.signing/signing.properties`. Passwords never belong in command arguments, source code, or Git.

```powershell
.\gradlew.bat :app:assembleRelease :app:bundleRelease
```

Public release certificate SHA-256:

```text
9C:A9:5A:2D:1B:BF:61:21:E3:77:56:11:A7:FF:08:50:D6:B7:1E:98:7B:85:48:8C:46:F6:B9:32:69:51:0F:D4
```

## In-app updates

Starting with 1.4.0, release builds check the public GitHub `releases/latest` endpoint at launch (at most every six hours) and through a 12-hour periodic WorkManager job. Android can defer background checks for battery or network conditions. Profile also offers a manual check. Debug builds do not offer production APK installation.

The canonical public release channel is [Pyrexus/Quanta-Share-Releases](https://github.com/Pyrexus/Quanta-Share-Releases/releases). The Android source repository remains private. Build and sign in this repository's GitHub Actions, download the verified signed artifact from the passing commit, and publish it in the releases-only repository. Publishing only to the private source repository cannot notify ordinary app users. No GitHub access token is included in the app.

Publish stable releases with a semantic `vMAJOR.MINOR.PATCH` tag and a signed asset named `Quanta-Share.apk`. The app ignores drafts, prereleases, same/older versions, foreign URLs, malformed digests, and unreasonable asset sizes. Android Download Manager saves the APK in the app's external files directory. Before opening Android's package installer, the app copies the APK into private internal storage, verifies size, the GitHub SHA-256 digest when available, package name, exact version name, increasing version code, and the installed app's signing certificate, then exposes only the verified private file through a narrow FileProvider. This prevents another app changing the checked bytes on older Android storage models. Installation always requires the user's Android confirmation. Keep signing identity and application ID unchanged to preserve application data.

The download-complete receiver only schedules reconciliation for the recorded Download Manager ID. It treats the broadcast as a hint and independently queries Download Manager and verifies the APK. Downloads and update availability remain visible in Profile when notification permission is denied.

## APKs from GitHub Actions

Every push runs `.github/workflows/android.yml`. The build job runs JVM tests, debug and release lint, and builds both APK variants plus an app bundle. Debug APKs are attached to every successful run. Trusted pushes to `main` also produce signed release APKs and app bundles. Artifacts remain downloadable for 30 days; published GitHub release assets provide the stable download.

Configure the four encrypted repository Actions secrets from the existing local key:

```powershell
.\scripts\configure-ci-signing.ps1 -Repository Pyrexus/Quanta-Share-Android
```

The script passes secrets directly through GitHub CLI stdin without logging them or putting them in process arguments. Signing material is restored only for `main`, and deleted after the build. Pull requests and other branches build debug APKs without the release identity. Protect `main` and review workflow changes from collaborators who can use repository secrets.

The separate device job runs native UI and protection tests on an API 36 emulator. Manually dispatch the workflow with `live_api` enabled to run the synthetic production transfer test as well. Routine pushes do not upload files to the live service.

Google sign-in requires the Firebase project configuration described in [Firebase setup](FIREBASE.md). Set `QS_FIREBASE_ANDROID_JSON` to the combined release/debug `google-services.json` content in GitHub Actions secrets. Trusted `main` builds require and validate this configuration. Before publishing build artifacts, CI checks the optimized release APK for the matching Google OAuth client ID and Firebase settings. Unconfigured development and pull-request builds compile with sign-in disabled. Google login and account restoration need a real account after the configured backend is deployed.

## Native device checks

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest
```

To enable the real upload/download test, use only a dedicated development emulator:

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.liveApi=true
```

This test uploads 64 MiB + 4,099 generated bytes by default, verifies the published hash, downloads bounded ranges, checks saved bytes, and checks that private transfer snapshots were cleared. Set `-Pandroid.testInstrumentationRunnerArguments.liveMiB=64` locally or the `live_mib` workflow input to select 1–4096 MiB. Use `2049` to cross 2 GiB or `3584` for 3.5 GiB + 4,099 bytes. Opt-in CI provisions a 16 GiB data partition and extends the device job deadline; the test checks local free space before generating the file, deletes its source before the download, and records both transfer durations. The timeout covers a sustained transfer; automatic network recovery remains bounded and integrity failures still stop the operation.

It does not use admin credentials. The test artifact is synthetic; live sharing is persistent, so the generated share may remain hosted until removed by the service owner. Device fixtures reset their local debug history. GitHub retains the live transfer result and synthetic UI screenshots in its device report artifact. Successful compilation of this fixture does not establish that a large live transfer was run; retain its `status: passed` result and byte count as execution evidence.

Android App Links require the public `/.well-known/assetlinks.json` to match the package and release certificate above. Google Play App Signing uses a separate certificate; add that certificate when configuring a Play release.
