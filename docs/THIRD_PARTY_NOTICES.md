# Third-party notices

The original Quanta Share Android application code is licensed under MIT; see the repository's `LICENSE` file.

The release app uses the following open-source projects. Their transitive runtime dependencies also retain their upstream copyright and license notices.

| Project | License | Source |
| --- | --- | --- |
| AndroidX, Jetpack Compose, Material 3, WorkManager, Biometric, Fragment | Apache License 2.0 | https://android.googlesource.com/platform/frameworks/support/ |
| Kotlin and Kotlin serialization/coroutines | Apache License 2.0 | https://github.com/JetBrains/kotlin, https://github.com/Kotlin |
| OkHttp and Okio | Apache License 2.0 | https://github.com/square/okhttp, https://github.com/square/okio |
| ZXing Core | Apache License 2.0 | https://github.com/zxing/zxing |
| Google Sans Flex | SIL Open Font License 1.1 | https://github.com/google/fonts/tree/main/ofl/googlesansflex |
| Phosphor Icons | MIT | https://github.com/phosphor-icons/core |

Full Apache and font license texts are packaged in `app/src/main/assets/licenses`. Font copyright notices are included in their corresponding OFL files. Versions are pinned in `gradle/libs.versions.toml`; dependency updates are reviewed through Dependabot.

Google Sans Flex is bundled as the original variable TTF, including its weight, optical size, width, slant, and roundness axes. Compose selects real variable weights and optical sizes for the type scale. Its upstream copyright, SIL Open Font License, and trademark notice are packaged in the application assets.

Development-only dependencies include JUnit, AndroidX Test, Espresso, MockWebServer, OkHttp TLS, and Compose tooling. JUnit 4 is licensed under EPL 1.0; the AndroidX, OkHttp, and Compose development tools above use Apache 2.0. These test and preview tools are not included in the minified release app.

## Phosphor Icons

The interface uses a subset of [Phosphor Duotone](https://github.com/phosphor-icons/core/tree/2b75f3ad12b420c9504ef05df8d2564a28f8500e/assets/duotone). `QuantaIcons.kt` renders the original vector paths with a slightly stronger secondary fill. The copyright and MIT license are bundled in `app/src/main/assets/licenses/Phosphor-MIT.txt`. Quanta's brand artwork remains original.
