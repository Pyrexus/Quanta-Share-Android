# Quanta Share Android

Native Kotlin, Jetpack Compose and Material 3 client for Quanta Share. Account-free file hosting, resumable transfers and private-by-link sharing.

Public service: https://tgstore.100coldice.workers.dev

Requires JDK 17 and Android SDK 36. Build with `./gradlew assembleDebug` or `gradlew.bat assembleDebug` on Windows. Release signing is read from ignored `.signing/signing.properties` or `QS_KEYSTORE_*` environment variables; credentials are never committed.

Development is recorded in small commits. Build, security, API and device verification records are added as features are completed.
