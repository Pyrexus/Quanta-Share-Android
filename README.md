<div align="center">

# Quanta Share for Android

**Big files. Small effort.**

Native file sharing and your personal Quanta Cloud. Pick files, share one link, keep everything close.

[![Release](https://img.shields.io/github/v/release/Pyrexus/Quanta-Share-Releases?style=flat-square&color=176b48)](https://github.com/Pyrexus/Quanta-Share-Releases/releases/latest)
[![Android](https://img.shields.io/badge/Android-8.0%2B-176b48?style=flat-square&logo=android&logoColor=white)](https://github.com/Pyrexus/Quanta-Share-Releases/releases/latest)
[![Build](https://github.com/Pyrexus/Quanta-Share-Android/actions/workflows/android.yml/badge.svg?branch=main)](https://github.com/Pyrexus/Quanta-Share-Android/actions/workflows/android.yml)
[![License](https://img.shields.io/badge/License-MIT-171717?style=flat-square)](LICENSE)

**[Download APK](https://github.com/Pyrexus/Quanta-Share-Releases/releases/latest/download/Quanta-Share.apk)** · [Release notes](https://github.com/Pyrexus/Quanta-Share-Releases/releases/latest) · [Web app](https://quanta-share.100coldice.workers.dev)

</div>

## Features

- **Instant sharing** — upload without signing up; send files directly from Android's Share menu.
- **Any file format** — photos, videos, documents, archives, and everything in between.
- **Batch sharing** — one compact link for selected files, with a swipeable media collection.
- **Resumable transfers** — real progress, upload/download speed, time remaining, pause, resume, retry, and cancellation recovery.
- **Continuous uploads** — one persistent connection overlaps sending and storage, with immediate sending for files whose size is known.
- **Verified downloads** — SHA-256 checks before files are saved to your chosen folder.
- **Link controls** — optional expiry and one-time downloads, with resumable sessions and continued access to your own Cloud files.
- **In-app updates** — GitHub release notifications, Android Download Manager, and verified installation that preserves app data.
- **Quanta Cloud** — sign in with Google to restore your library across devices, with folders, search, media filters, usage statistics, rename, move, and downloads.
- **Native previews** — images with pinch and pan, animated GIFs, video, audio, multipage PDFs, text, and information for other files.
- **Personal sharing** — use your Google name and photo, or share files anonymously; account settings live in Profile.
- **Beautiful QR sharing** — export a styled PNG with the Quanta logo.
- **Material 3** — Sora + Inter, smooth motion, clear light mode, and true OLED black.
- **Privacy controls** — encrypted cloud sessions, local history, and transfer copies, with optional biometric/device lock. Screenshots are available.
- **Thoughtful defaults** — smooth motion and unmetered-network options; no ads or analytics SDKs.

## Screenshots

<p align="center">
  <img src="docs/screenshots/home-light.png" width="300" alt="Quanta Share home in light mode" />
  &nbsp;
  <img src="docs/screenshots/home-oled.png" width="300" alt="Quanta Share home in OLED black mode" />
</p>

## Install & start sharing

1. **[Download Quanta-Share.apk](https://github.com/Pyrexus/Quanta-Share-Releases/releases/latest/download/Quanta-Share.apk)** and open it. Allow installation from your browser or file manager if Android asks. Requires **Android 8.0 or later**.
2. Tap **Choose files**, select your files, choose batch or separate links, and share the finished link.

To receive a file, open or paste a Quanta Share link, tap **Save file**, and choose its destination.

## Tech stack

| Area | Technology |
| --- | --- |
| Language & UI | Kotlin · Jetpack Compose · Material 3 |
| Networking | OkHttp · Quanta Share HTTPS API |
| Background transfers | Android user-initiated jobs · WorkManager |
| Local protection | Android Keystore · AES-256-GCM |
| File integrity | SHA-256 · verified, bounded download ranges |
| Build & CI | Gradle · GitHub Actions · JVM + Android emulator tests |

## Privacy & hosting

Published links have **no scheduled expiry**. Anyone with a link or QR code can download its file. Device storage, service capacity, availability, and content rules apply. Removing local history does not delete hosted files; keep your own copies of important data.

## Development & support

Every push builds an APK and runs automated checks. Trusted pushes to `main` also build signed release APKs and app bundles. Use **GitHub Releases** for the installable app; development artifacts are retained for 30 days.

[Build & signing](docs/BUILD.md) · [Firebase setup](docs/FIREBASE.md) · [API guide](docs/API.md) · [Security](SECURITY.md) · [Licenses](docs/THIRD_PARTY_NOTICES.md)

For help, use **Profile → Support & report misuse** or [GitHub Issues](https://github.com/Pyrexus/Quanta-Share-Android/issues). Report security issues privately as described in [SECURITY.md](SECURITY.md).

<div align="center">

A project from **Quanta Labs** · Open source under the **[MIT License](LICENSE)**

</div>
