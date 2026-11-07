# Third-party notices

The original Quanta Share Android application code is licensed under MIT; see the repository's `LICENSE` file.

The release app uses the following open-source projects. Their transitive runtime dependencies also retain their upstream copyright and license notices.

| Project | License | Source |
| --- | --- | --- |
| AndroidX, Jetpack Compose, Material 3, WorkManager, Biometric, Fragment | Apache License 2.0 | https://android.googlesource.com/platform/frameworks/support/ |
| Kotlin and Kotlin serialization/coroutines | Apache License 2.0 | https://github.com/JetBrains/kotlin, https://github.com/Kotlin |
| OkHttp and Okio | Apache License 2.0 | https://github.com/square/okhttp, https://github.com/square/okio |
| ZXing Core | Apache License 2.0 | https://github.com/zxing/zxing |
| Sora | SIL Open Font License 1.1 | https://github.com/sora-xor/sora-font |
| Inter | SIL Open Font License 1.1 | https://github.com/rsms/inter |

Full Apache and font license texts are packaged in `app/src/main/assets/licenses`. Font copyright notices are included in their corresponding OFL files. Versions are pinned in `gradle/libs.versions.toml`; dependency updates are reviewed through Dependabot.

The hero uses a static 800-weight instance of the bundled Sora variable font (`sora_extrabold.ttf`), generated with fontTools' variable-font instancer. Its upstream copyright and SIL Open Font License remain included.

Development-only dependencies include JUnit, AndroidX Test, Espresso, MockWebServer, OkHttp TLS, and Compose tooling. JUnit 4 is licensed under EPL 1.0; the AndroidX, OkHttp, and Compose development tools above use Apache 2.0. These test and preview tools are not included in the minified release app.
