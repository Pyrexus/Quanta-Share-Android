# Android interaction audit — 11 November 2026

Base: latest `origin/main`, `c7952da`. This branch contains one commit for each of the three confirmed app bugs below, plus a separate CI readiness correction. The audit used synthetic local records, a local HTTPS server, JVM tests, and a native Android 16 emulator. Production uploads and account settings were not changed.

| ID | Severity | Real-life trigger | Previous result | Correction |
| --- | --- | --- | --- | --- |
| APP-01 | Medium | Turn on Save uploads to Cloud while signed out | The sign-in warning appeared, but the preference still turned on and blocked later uploads | Reject the unavailable preference change before saving it |
| APP-02 | High | Install the app without signing in, or sign out after enabling Cloud saving | Choose files directed the user to sign-in instead of allowing anonymous sharing | Start with Cloud saving off; disable it when the signed identity is removed or no login is present at startup |
| APP-03 | High | Finish an anonymous batch while its collection request fails, then tap Refresh after reconnecting | Refresh returned immediately because no Google account was signed in, leaving uploaded files without a batch link | Retry pending publication for the existing anonymous identity |

## APP-01 — A rejected Cloud toggle still changed the setting

1. Use the app while signed out and with **Save uploads to Cloud** off.
2. Open **Profile** and turn that switch on.
3. The app opens the sign-in settings and explains that login is required.
4. Before the fix, the switch was nevertheless saved as enabled. Returning to Home and choosing a file then required sign-in.

`QuantaViewModel.preferences()` displayed the warning but continued to its repository write. It now returns from the action after the warning. The preference remains off, so the next anonymous upload remains available. Signing in still permits the same switch to turn on normally.

Validation: `NativeUiTest.signedOutCloudToggleDoesNotChangeAnonymousUploadPreference` calls the actual ViewModel, waits for its action, checks the stored preference, and confirms the sign-in screen appears. It passed on the Quanta_36 Android 16 emulator.

## APP-02 — Fresh installs and sign-out blocked anonymous sharing

Fresh-install reproduction:

1. Install a fresh debug build or clear its local data.
2. Keep the app signed out.
3. Tap **Choose files** on Home.
4. Previously, the default `saveToCloud=true` caused the app to open sign-in.

Sign-out reproduction:

1. Sign in and enable **Save uploads to Cloud**.
2. Sign out.
3. Tap **Choose files**.
4. Previously, removing the account left the dependent preference enabled, so anonymous sharing was blocked.

The default is now off. Removing the Cloud identity also clears Cloud saving and the account's display name. Startup repairs the preference when the Firebase login has ended. Other preferences, existing hosted files, and local transfer history are retained.

Older vaults omitted the former true default when serializing preferences. The migration preserves that value for an existing linked account, and new vaults explicitly encode the preference so a deliberately disabled setting stays disabled after restart.

Validation: repository regressions cover fresh defaults, sign-out followed by reopening the encrypted vault, preservation of unrelated settings, the older signed-in default, and a new explicit off choice. `NativeUiTest.signedOutDefaultAllowsChoosingAnonymousFiles` checks the actual file-selection gate. The existing login-required test explicitly enables Cloud saving to continue verifying that gate independently.

## APP-03 — Anonymous batch publication could not retry

1. Share two files as an anonymous batch with Cloud saving off.
2. Let both file uploads finish, then interrupt connectivity while the app requests the collection link.
3. The individual upload capabilities remain retained, and the app reports that the batch link is waiting for a connection.
4. Restore connectivity and tap **Refresh** from the file details.
5. Previously, `refreshCloud()` returned early while signed out, so it never retried collection creation. Uploading another file could incidentally trigger publication, but the offered recovery action did nothing.

The signed-out refresh path now runs the existing `CloudPublishing.sync()` operation for the retained anonymous identity. It creates the collection from the completed upload capabilities and clears them only after publication succeeds. It continues to show the signed-out Cloud screen and does not create a Google login requirement.

Validation: `PublicationRetryTest` uses the real ViewModel and a synthetic local HTTPS server. The first collection request returns 503; the second succeeds. It checks that the user remains signed out, both files receive the same batch URL, and retained publication tokens are cleared after success.

Before the fix, the device test failed waiting for the first collection request after Refresh. After the fix, the complete native selection passed **7/7 cases** on the Quanta_36 Android 16 emulator. Final validation also passed **95 JVM tests**, debug and release lint, and the debug APK build:

```powershell
gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:lintRelease :app:assembleDebug :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=app.quantashare.android.NativeUiTest,app.quantashare.android.PublicationRetryTest"
```

The test APK is `app/build/outputs/apk/debug/app-debug.apk`. It uses the separate `.debug` application ID. The local Firebase setup and all pre-existing edits to `docs/FIREBASE.md` were preserved.

## Coverage and testing limits

Reviewed the selection and duplicate-confirmation flow, settings and account transitions, Cloud operations, receive-link inspection, transfer pause/resume/cancel paths, publication recovery, and native media lifecycle code. Existing JVM tests cover scoped URL handling, upload checkpoints and retries, exact download ranges, integrity verification, encrypted local state, and transfer recovery.

The native regressions use synthetic accounts and completed records. They do not require a real Google sign-in, alter a production account, or perform a production upload. File-provider permission behavior, physical-device interruptions, and real Google account switching remain additional manual acceptance scenarios; this audit does not establish that every possible interaction is bug-free.

## CI follow-up — Disabled animation prevented device tests from starting

The PR's build job passed, but [device verification run 42953005465](https://github.com/Pyrexus/Quanta-Share-Android/actions/runs/42953005465) timed out before running tests. The workflow starts its emulator with `-no-boot-anim`; the readiness script required `init.svc.bootanim=stopped`. A disabled service never starts and can remain unset.

The same failure was reproduced locally on Quanta_36: `sys.boot_completed=1`, `init.svc.bootanim` empty, `debug.sf.nobootanimation=1`, and `pm path android` successful. [Android 16 SurfaceFlinger](https://android.googlesource.com/platform/frameworks/native/+/refs/heads/android16-release/services/surfaceflinger/SurfaceFlinger.cpp) does not start the boot-animation service when that disabled flag is set.

The extracted readiness function now accepts a stopped animation or an empty service with the explicit disabled flag. It still requires boot completion and a successful package-manager response; the existing app/System UI crash and ANR checks remain in place. Failed property queries, an active animation, and an empty service without the flag continue to block tests.

Validation: all 11 mocked readiness cases passed, shell syntax checks passed, and the actual readiness function succeeded against the previously rejected local emulator. The mocked cases run in device CI before launching the emulator. No Android application code changed in this CI follow-up.
