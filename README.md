<div align="center">

<img src="docs/readme-assets/quanta-logo.svg" width="76" height="76" alt="Quanta Share" />

# Quanta Share for Android

### Big files. Small effort.

Native file sharing and personal cloud storage, built for Android.<br />Send a link. Keep your files close. Pick up where you left off.

[![Release](https://img.shields.io/github/v/release/Pyrexus/Quanta-Share-Releases?style=flat-square&color=425bf0)](https://github.com/Pyrexus/Quanta-Share-Releases/releases/latest) [![Android](https://img.shields.io/badge/Android-8.0%2B-425bf0?style=flat-square&logo=android&logoColor=white)](https://github.com/Pyrexus/Quanta-Share-Releases/releases/latest) [![CI](https://img.shields.io/badge/CI-GitHub%20Actions-334155?style=flat-square&logo=githubactions&logoColor=white)](https://github.com/Pyrexus/Quanta-Share-Android/actions/workflows/android.yml) [![License](https://img.shields.io/badge/License-MIT-334155?style=flat-square)](LICENSE)

**[Download APK](https://github.com/Pyrexus/Quanta-Share-Releases/releases/latest/download/Quanta-Share.apk)** · **[Release notes](https://github.com/Pyrexus/Quanta-Share-Releases/releases/latest)** · [Open web app](https://quanta-share.100coldice.workers.dev) · [API documentation](https://quanta-share.100coldice.workers.dev/docs)

</div>

## Built for everyday sharing

Quanta Share is a native Android client for sharing original files and managing a personal Quanta Cloud library. Share without an account, or sign in with Google to keep your files available across devices. This private repository contains the Android application and its build, signing, and device-test workflows. The [API](https://github.com/Pyrexus/Quanta-Share-API) and [web application](https://github.com/Pyrexus/Quanta-Share) are independently maintained repositories.

| Capability | What you can do |
| :--- | :--- |
| **↗ Continuous transfers** | Start sending known-size files directly, follow live speed and ETA, and pause, resume, retry, or cancel transfers. |
| **☁ Personal cloud** | Browse folders, search files, filter media, inspect storage use, rename and move entries, and retrieve originals. |
| **⏱ Sharing controls** | Choose an expiry or keep a link open. Permit one resumable download session per file. |
| **▦ Batch sharing** | Share several files through one compact link with a swipeable collection. |
| **◈ Native previews** | Inspect images, GIFs, video, audio, multipage PDFs, and text. Export branded QR cards for your links. |
| **↓ Verified downloads** | Download bounded ranges and check SHA-256 before saving the file to your chosen destination. |
| **⟳ App updates** | Receive release notifications, download with Android Download Manager, and open the package installer after verification. |
| **◐ Android-first design** | Jetpack Compose, Material 3, Sora and Inter, readable light mode, OLED dark mode, and optional device or biometric lock. |

## A closer look

<p align="center">
  <img src="docs/readme-assets/android-home.png" width="280" alt="Quanta Share 1.4.0 Android home screen in light mode" />
  &nbsp;&nbsp;
  <img src="docs/readme-assets/android-share.png" width="280" alt="Android sharing screen with expiry and one-time download controls" />
</p>

*Release home screen and sharing controls. The example file is synthetic.*

## Install and start sharing

1. **[Download Quanta-Share.apk](https://github.com/Pyrexus/Quanta-Share-Releases/releases/latest/download/Quanta-Share.apk)** from the public release channel. Android **8.0 or later** is required.
2. Open the APK and allow installation from your browser or file manager if Android requests it.
3. Choose files in the app or use Android's Share menu. Select separate links or a batch, choose any sharing limits, and send the finished link.

To receive a file, open or paste a Quanta Share link and choose where to save the original. Sign in from **Profile** to retain uploads in your Cloud library and restore it on another device.

### Updates that keep your data

Use **Profile → App updates** to check manually. Stable releases are also checked at launch and through Android's background scheduler; notifications depend on your notification settings. Background checks can be deferred by the operating system.

The app uses Android Download Manager, verifies the package and signing identity, and then opens Android's package installer for your confirmation. Official updates retain the same application ID and signing certificate to preserve app data. Do not uninstall the existing app before updating.

**[Public release channel](https://github.com/Pyrexus/Quanta-Share-Releases)** · [Update and signing details](docs/BUILD.md#in-app-updates)

## Sharing and storage behavior

- **Expiry starts after publication.** Choose a lifetime for the shared link, or leave it open until revoked or removed.
- **One-time means one resumable session.** The recipient can retry or seek for up to 24 hours within the link's expiry. One-time links do not expose previews.
- **Your Cloud copy stays separate.** Expired or used public links do not remove the file from your signed-in library.
- **Transfers stay bounded.** Known-size files start sending without a complete preparation copy. Providers that cannot report a size may require preparation first.
- **Files remain original.** Sharing preserves the original format; preview support depends on the file type and device.

Storage capacity, availability, and transfer speed depend on the service and network. Keep independent copies of important files. Removing local history does not delete hosted content.

## Architecture

```mermaid
flowchart LR
    UI[Compose interface] --> Transfers[Transfer coordinator]
    Transfers --> API[Quanta Share API]
    API --> Cloud[Quanta Cloud]
    Transfers --> Device[Android storage]
```

| Layer | Implementation |
| :--- | :--- |
| Language and UI | Kotlin · Jetpack Compose · Material 3 |
| Networking | OkHttp · HTTPS · continuous WebSocket uploads |
| Background transfers | User-initiated Android jobs · WorkManager |
| Account sign-in | Credential Manager · Firebase Authentication · Google |
| Local protection | Android Keystore · AES-256-GCM |
| File integrity | SHA-256 · validated HTTP ranges |
| Updates | Public GitHub releases · Download Manager · package installer |
| Build and verification | Gradle · GitHub Actions · JVM and emulator tests |

## Development

Use **JDK 17** and **Android SDK platform 36**, or open the repository in Android Studio. The checked-in Gradle wrapper selects and verifies the required Gradle distribution.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:lintRelease :app:assembleDebug
```

On Windows, use `gradlew.bat` in place of `./gradlew`. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

### API and website configuration

The app sends REST, WebSocket, preview, and download requests to the API, while shared links and QR cards use the website. The defaults preserve the production service and existing links:

| Setting | Default | Purpose |
| :--- | :--- | :--- |
| `quantaApiOrigin` | `https://tgstore.100coldice.workers.dev` | API transport and file bytes |
| `quantaWebOrigin` | `https://quanta-share.100coldice.workers.dev` | Share links, QR cards, and Android app links |

Override the settings with Gradle properties when building against another deployment:

```sh
./gradlew :app:assembleDebug -PquantaApiOrigin=https://api.example.com -PquantaWebOrigin=https://share.example.com
```

Both values must be HTTPS origins without credentials, paths, queries, or fragments. The API's `PUBLIC_ORIGIN` must equal the website origin. Public metadata may advertise website links, but Android reconstructs file requests on its configured API origin; account and upload credentials stay scoped to that origin. See [API integration](docs/API.md) for one-time session and capability behavior.

| Documentation | Purpose |
| :--- | :--- |
| [Build and signing](docs/BUILD.md) | Local builds, CI artifacts, signing identity, and release publishing |
| [Firebase setup](docs/FIREBASE.md) | Configure Google sign-in for development and release builds |
| [API guide](docs/API.md) | Client integration and transfer behavior |
| [Security](SECURITY.md) | Protection model and private vulnerability reporting |
| [Third-party notices](docs/THIRD_PARTY_NOTICES.md) | Dependency licenses and acknowledgments |

CI checks JVM tests, lint, APK builds, and native emulator behavior. Trusted `main` builds produce signed artifacts; the public release repository hosts installable versions. Live service-transfer tests are opt-in and use synthetic data.

## Security and privacy

Cloud content uses **service-managed encryption at rest**, not end-to-end encryption. The service owner can retrieve files for support and operations. Local account sessions and private transfer state use Android's protection facilities. The app contains no owner or storage-service credentials, advertising integration, or analytics SDK.

Download verification checks integrity and application identity; it does not determine whether a shared file is safe to open. Use files from trusted sources. Report vulnerabilities privately through [SECURITY.md](SECURITY.md), and keep credentials and active private links out of public reports.

## Contributing and support

Use **Profile → Support & report misuse** for service support, or [Issues](https://github.com/Pyrexus/Quanta-Share-Android/issues) for reproducible application bugs and focused proposals. Contributors with source access should follow the existing Kotlin conventions and include relevant unit or device validation.

Looking for the server or web interface? Visit the private [Quanta Share API](https://github.com/Pyrexus/Quanta-Share-API) and [Quanta Share web](https://github.com/Pyrexus/Quanta-Share) repositories. Public downloads remain available through [Quanta Share Releases](https://github.com/Pyrexus/Quanta-Share-Releases).

---

<div align="center">

A project from **Quanta Labs** · Released under the **[MIT License](LICENSE)**

</div>
