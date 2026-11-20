# Android security and transfer validation — 20 November 2026

The candidate prevents a progressing download from being terminated by the
metadata request deadline, automatically recovers temporary download failures,
and scopes native media credentials to the configured API. This report covers
Android code and synthetic runtime checks. It does not establish that a complete
3.5 GiB payload was transferred by the Android app.

## Findings and changes

| Area | Previous behavior | Candidate behavior | Evidence |
| --- | --- | --- | --- |
| Download deadline | Range downloads and bounded previews inherited the metadata client's 120-second whole-request deadline. A slow response could fail while bytes continued arriving. | A separate download client has no whole-request deadline and a 90-second idle read deadline. Responses remain bounded and verified. | `QuantaApiTest` completes a throttled response beyond a deliberately short metadata deadline and checks that a stalled response remains a retryable transport failure. |
| Repeated disconnects | Download claims, metadata, and ranges stopped after three replay-safe attempts. | Downloads use the existing transfer recovery policy: bounded retries for up to 20 minutes, server cooldowns, and immediate cancellation. Authorization, certificate verification, and integrity failures stop. | `TransferEngineTest` delivers three consecutive 503 responses, then completes the fourth request with the same range and one-time session and verifies saved bytes. |
| Native media redirects | Audio/video players used Android's default cross-domain redirect behavior when attaching an owner bearer header. | Initial media URLs must match the API origin, owner tokens are validated, and native players receive `android-allow-cross-domain-redirect: 0`. Local content providers receive no owner header. | `UrlPolicyTest` rejects foreign hosts, ports, HTTP, and injected owner headers; checks the native redirect control and anonymous media headers. |
| Cancellation test accuracy | A blocked-provider test began a one-second cancellation timer before TLS setup. Busy runners could time out before the provider read began. | The test waits for the actual blocked read, then requires cancellation and descriptor closure within two seconds. | Final full JVM suite: 103 tests, zero failures/errors/skips. |
| Large-file verification | The opt-in native fixture accepted at most 256 MiB. | The fixture accepts up to 4096 MiB; CI allocates a 16 GiB data partition for opt-in runs. It checks free space, removes its generated source before downloading, verifies the result, and records both transfer durations. | Instrumentation fixture compiled. JVM ranges cross the signed 32-bit boundary and address the final bytes of a 3.5 GiB file without allocating that file in memory. |

Native media hardening is defense against redirected credentials; this audit did
not reproduce an existing API route redirecting private media to an attacker.
Android's native implementation still permits same-host redirects between ports.
The initial URL is strictly scoped, and the API's no-redirect media routes remain
part of the trust boundary.

## Final verification

- Validated application/test source revision: `3a6fb0d0e59e9c1877b827934ab48f38201d01be`.
- JVM tests: **103/103 passed**, zero errors or skips.
- Debug and release lint: **passed**, zero errors; 57 warnings per variant.
- Debug application APK and instrumentation APK: **assembled successfully**.
- API 36 native run: **8/8 passed** in **42.071 seconds**, using synthetic/local
  fixtures with 1536 MiB emulator RAM and animations disabled.
- Native checks cover app-lock protection, malformed shared input, updater
  provider boundaries, cancellation checkpoints, separate API/web origins,
  one-time range sessions, private Cloud authorization, WebSocket resume, and
  retryable anonymous collection publication.
- All Android log buffers were cleared after service readiness for the final
  run. No new ANR or crash events appeared during its measurement window. The
  emulator and verification Java processes were stopped afterward.

An earlier 1024 MiB run also passed all eight app tests, but its event-buffer
boundary was incomplete. Stock-emulator startup ANRs were observed before the
final run as well. These are disclosed fixture limitations: the final evidence
establishes the measured app/contract run after service readiness, not cold-boot
stability of the emulator or every Android device.

The sanitized execution record and APK digests are in
[the validation JSON](validation/android-security-transfers-2026-11-20.json).
The native test output is retained in
[the instrumentation log](validation/android-native-focused-2026-11-20.txt).

## Large-transfer scope

The JVM test requests exact four-byte ranges across byte `2,147,483,648` and at the
end of a `3,758,096,384`-byte (3.5 GiB) file. This proves Long-sized request/response
validation at those positions; it is not a full native upload/download benchmark.

For a complete native test, use `liveMiB=2049` to cross 2 GiB or `liveMiB=3584`
for 3.5 GiB + 4,099 generated bytes. The existing local emulator has a roughly
6 GiB data partition with about 4.2 GiB free, which cannot hold the required
two-copy 3.5 GiB fixture. That payload was deliberately not run here. The
companion API work provides separately scoped backend large-transfer evidence;
it must not be presented as Android device throughput or a native payload run.

These changes preserve the existing API protocol, share links, account sessions,
package identity, and signing identity. Android already accepts the backend's
new 22-character share aliases. No live account login, live private-file deletion,
APK release, or production deployment was performed for this Android audit.
