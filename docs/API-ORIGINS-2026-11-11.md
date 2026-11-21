# Independent API and web origins

The Android migration is on `split/api-client`, based on audited commit `093b8ac`. The Android application version remains `1.4.0` / code `8`; this work does not publish an Android release.

| Use | Default origin | Build setting |
| --- | --- | --- |
| REST, upload WebSockets, public bytes/previews, private Cloud content | `https://tgstore.100coldice.workers.dev` | `quantaApiOrigin` → `BuildConfig.API_ORIGIN` |
| Share/collection URLs, QR cards, incoming-link normalization, website navigation, app-link host | `https://quanta-share.100coldice.workers.dev` | `quantaWebOrigin` → `BuildConfig.WEB_ORIGIN` |

Both settings are validated and safely quoted in generated Java. They accept HTTPS origins, optional ports, and an optional trailing slash. Credentials, path prefixes, query strings, fragments, and insecure HTTP are rejected. The API service's `PUBLIC_ORIGIN` must match the chosen web origin. Setting both client origins to the website preserves the existing gateway transport.

## Capability and transport behavior

Public metadata retains canonical website share, download, and preview URLs. Android validates those URLs but reconstructs actual byte requests on its fixed API origin from the validated capability. Private Cloud content metadata must use the API origin and the exact file ID/path. REST and WebSocket clients never allow the canonical website origin to receive account or upload credentials merely because it is a valid share-link host.

A one-time download reserves its session through the API, then sends the same persisted `X-Download-Session` on API HEAD and range requests. The client explicitly disables cookies. Returning a website download URL or a browser session cookie does not change the request destination or spend another claim during resume.

Existing official `tgstore` `/s` and `/c` links remain valid inputs and normalize to the website. Copy/share/QR actions and displayed local-history links normalize outward links, including older short and collection URLs. Private Cloud routes are excluded from public-link parsing.

## Validation

The network, upload-socket, and transfer-engine JVM fixtures now use separate HTTPS API and website servers. The website fixture must receive zero transport requests. Tests cover multipart and streamed uploads, durable checkpoint resume, completion, public metadata, one-time reservation and ranges, collections, Firebase exchange bodies, and private Cloud capabilities. Invalid private Cloud content URLs pointing at the website are rejected.

`ApiOriginsTest` runs matching native HTTPS contracts on Android 16: canonical outward URLs with direct API claims/ranges, Firebase/Cloud/collection capabilities, and WebSocket resume from a retained checkpoint. These use synthetic local certificates and payloads; they do not bypass a real Google account or perform a production upload.

Build-property checks generated distinct quoted origins with trailing-slash normalization. Insecure API and credential-bearing website origins failed configuration as required. Final generated defaults remained the direct API plus canonical website, and the app version remained unchanged.

Final JVM validation passed **98 tests**. Debug and release lint and the debug APK build passed against the final sources. The local HTTPS split-origin contracts and existing native interaction regressions passed **10 device cases** on Quanta_36 / Android 16. No production transfer was performed for these checks.

## Resumed verification

The migration is published in [PR #7](https://github.com/Pyrexus/Quanta-Share-Android/pull/7), including the prerequisite interaction fixes in [PR #6](https://github.com/Pyrexus/Quanta-Share-Android/pull/6). The README now documents independent origin configuration, and Firebase setup links to the separate API and web repositories. The Firebase guide's simpler resource description was retained; its stray heading text was removed and production CI requirements were clarified.

The resumed local Gradle check completed successfully with debug/release lint, 98 matching JVM test results, and debug APK assembly. Gradle reused unchanged test and build outputs. A fresh local headless emulator startup produced a System UI startup ANR before it completed boot; that attempt is excluded from native test evidence. The previous 10 passing native cases above describe the earlier run against the same app sources. [Current PR checks](https://github.com/Pyrexus/Quanta-Share-Android/pull/7/checks) provide independent Linux build and native device verification.

The test APK is `app/build/outputs/apk/debug/app-debug.apk`. This migration keeps app version `1.4.0` / code `8` and does not publish an Android release. API deployment and the synthetic production transfer are reported by the independent API repository. Temporary local files remain untracked.
