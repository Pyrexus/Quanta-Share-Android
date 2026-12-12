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
| Google Material Symbols Round | Apache License 2.0 | https://github.com/google/material-design-icons |

Full Apache and font license texts are packaged in `app/src/main/assets/licenses`. Font copyright notices are included in their corresponding OFL files. Versions are pinned in `gradle/libs.versions.toml`; dependency updates are reviewed through Dependabot.

Google Sans Flex is bundled as the original variable TTF, including its weight, optical size, width, slant, and roundness axes. Compose selects real variable weights and optical sizes for the type scale. Its upstream copyright, SIL Open Font License, and trademark notice are packaged in the application assets.

Development-only dependencies include JUnit, AndroidX Test, Espresso, MockWebServer, OkHttp TLS, and Compose tooling. JUnit 4 is licensed under EPL 1.0; the AndroidX, OkHttp, and Compose development tools above use Apache 2.0. These test and preview tools are not included in the minified release app.

## Google Material Symbols Rounded

The UI uses official [Google Material Symbols Rounded](https://github.com/google/material-design-icons/tree/master/symbols/web) vectors (weight 400, optical size 24), distributed under the [Apache License 2.0](https://github.com/google/material-design-icons/blob/master/LICENSE). Their original SVG path data is embedded in `QuantaIcons.kt` and rendered by Compose `ImageVector`. The original Quanta brand artwork is retained. A copy of the Apache License is bundled in `app/src/main/assets/licenses/Apache-2.0.txt`.
