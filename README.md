# Quanta Share for Android

**Big files. Small effort.** Send a file, get a link, and share it with anyone. No account or login needed.

[**Download the Android app**](https://github.com/Pyrexus/Quanta-Share-Android/releases/latest) · [Open the web version](https://tgstore.100coldice.workers.dev) · [Latest app builds](https://github.com/Pyrexus/Quanta-Share-Android/actions/workflows/android.yml)

[![Android verification](https://github.com/Pyrexus/Quanta-Share-Android/actions/workflows/android.yml/badge.svg)](https://github.com/Pyrexus/Quanta-Share-Android/actions/workflows/android.yml)

## Get started

You need a phone or tablet running **Android 8.0 or newer**.

1. Open **Download the Android app** above and download the file ending in **`.apk`**. This is the Android app installer.
2. Open the downloaded file. If Android asks, allow your browser or file app to install it.
3. Open **Quanta Share**. You can start sharing immediately.

Choose the release APK for everyday use. Files labelled **debug** are development builds. The app is distributed through this repository; a Play Store listing is not part of this release.

## Send a file

1. Tap **Choose files** and select what you want to send.
2. Watch the upload in **Transfers**. You can pause it and continue later.
3. When the link is ready, tap **Share link** or copy it into a message. You can also show a QR code.

Already viewing a file in another app? Open Android's **Share** menu, choose **Quanta Share**, and confirm the files you want to upload. You can select several files; each completed file gets its own link.

## Receive a file

Open a Quanta Share link, or paste it into the app using **Have a Quanta link?** on the home screen. Check the file details, choose **Save file**, and select where you want it saved. The app checks the completed download before saving it.

People receiving your link can use the website even if they do not have the Android app.

## Small details that make sharing easier

- **No account needed:** no sign-up, profile, or password to manage.
- **Any file format:** photos, videos, documents, archives, and other file types are welcome.
- **No app-set file size limit:** large files are uploaded in smaller pieces, with progress and resume controls.
- **Your own library:** find saved links, search your history, and favorite files you use often.
- **Light or OLED black:** choose your preferred appearance, or follow your phone's theme.
- **Optional app lock:** protect your local library with your phone's biometrics or screen lock.
- **More control:** hide screenshots and Recents, reduce motion, or wait for an unmetered connection such as Wi-Fi.

## A few clear answers

**How long do links last?**

Completed public links have no scheduled expiry. Hosting still depends on service availability, capacity, and content rules. Keep your own copy of important files.

**Who can download my file?**

Anyone with its link or QR code. There is no public file directory, but a link is access, so share it thoughtfully.

**Why does the app need free space on my phone?**

It keeps a private temporary copy while preparing an upload or checking a download. Completed transfer copies are cleared. Files you save to a folder stay there until you remove them.

**Does removing an entry delete the hosted file?**

No. Removing an entry or clearing history affects this device's library. It does not revoke a published link or delete files from a folder you chose.

**What permissions does it use?**

Android's file picker gives access to files you choose. Transfer notifications keep you informed. Biometrics are optional for app lock. The app does not ask for your contacts, camera, microphone, or location, and includes no advertising or analytics SDKs.

**How is my data protected?**

Files travel over an encrypted HTTPS connection. Local history and private transfer copies are encrypted on the device, and downloads are checked before saving. Hosting encryption is managed by Quanta Share's servers. Read **Privacy & content policy** inside the app for the details.

**Where can I get help or report a file?**

Open **Settings → Support & report misuse**, or use **Report this file** in file details. The app opens the service's published contact; when no email is configured, it opens the website. For an app problem, use this repository's [Issues page](https://github.com/Pyrexus/Quanta-Share-Android/issues). Report security vulnerabilities privately as described in [SECURITY.md](SECURITY.md).

## For developers

This is a native Kotlin app using Jetpack Compose and Material 3, connected to Quanta Share's public API. Builds and tests run automatically on every push. Successful runs attach downloadable APKs; trusted pushes to `main` also produce signed release builds. Development is recorded in focused commits.

| Guide | What it explains |
| --- | --- |
| [Build and signing](docs/BUILD.md) | Open the project, build an APK, configure Actions, and keep the release key safe |
| [API guide](docs/API.md) | Uploads, downloads, resume, and file verification |
| [Security](SECURITY.md) | Protection measures, practical boundaries, and private reporting |
| [Third-party notices](docs/THIRD_PARTY_NOTICES.md) | Dependency and font licenses |

Made by **Pyrexus**. Original application code: [MIT license](LICENSE). Sora and Inter fonts: SIL Open Font License.
