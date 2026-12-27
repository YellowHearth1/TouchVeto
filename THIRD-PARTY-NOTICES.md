# Third-party notices

TouchVeto itself is licensed under [Apache-2.0](LICENSE). The only third-party files copied into this
repository are the Gradle wrapper, three small icons, the logo and one picture.

The picture `docs/img/stand-with-ukraine.webp` at the top of the README is not a part of the app. It is drawn by
[BuffyHunter21](https://buffyhunter21.neocities.org/) and licensed under CC BY 4.0
(<https://creativecommons.org/licenses/by/4.0/>). Changes: scaled down and converted to WebP. The licence of this
repository does not cover it.

The logo of TouchVeto, the corner of a screen with an orange paw print, is drawn by
[BuffyHunter21](https://buffyhunter21.neocities.org/) and licensed under CC BY 4.0
(<https://creativecommons.org/licenses/by/4.0/>). It is `docs/img/icon.png` (scaled down) and the icon of the app:
`ic_launcher_foreground` and `ic_launcher_monochrome` in `app/src/main/res/drawable/`. Changes in the app: traced as
vector shapes, made smaller so that no launcher cuts it off, and a version in one color. The licence of this repository
does not cover the logo.

| Component | Where it is used | Licence |
|---|---|---|
| AndroidX: Activity, Lifecycle, Compose UI and Material 3 (The Android Open Source Project) | in the app | Apache-2.0 |
| Kotlin standard library (JetBrains) | in the app | Apache-2.0 |
| kotlinx.coroutines (JetBrains) | in the app | Apache-2.0 |
| [Material Symbols](https://github.com/google/material-design-icons) (Google): `ic_arrow_back`, `ic_check`, `ic_close` in `app/src/main/res/drawable/` | in the app | Apache-2.0 |
| Gradle wrapper (`gradlew`, `gradle/wrapper/`) | building | Apache-2.0 |
| Android Gradle Plugin, Kotlin Compose compiler plugin | building | Apache-2.0 |
| JUnit 4 | tests only, not in the app | EPL-1.0 |

The full text of Apache-2.0 is in [LICENSE](LICENSE).
