# Third-party notices

The app's own code and artwork are under the [Apache License, Version 2.0](LICENSE). Everything on this page belongs to other people and keeps its own license.

---

## Pixel weather, from chatcn

- **Original:** [Pixel weather](https://chatcn.dev/docs/components/pixel-weather) by Aaditya Chowdhury
- **License:** [chatcn License](https://chatcn.dev/docs/license). It is **not** open source, and the Apache License does **not** cover these parts.
- **What is adapted:** the lake scene, light, weather effects, numerals and drag behavior. They were rewritten in Kotlin and OpenGL ES to run natively on Android at any screen size.

These files are adapted from it, in whole or in part. Paths start at `app/src/main/`.

| File | What it holds |
| :--- | :--- |
| `java/com/biplov/skymere/art/LakeArt.kt` | Mountains, trees, cottage, jetty and reeds |
| `java/com/biplov/skymere/scene/Weather.kt` | Day curves, colors, light and weather kinds |
| `java/com/biplov/skymere/scene/Frame.kt` | Light values, clouds, rain, snow, stars, birds and the boat |
| `java/com/biplov/skymere/scene/Overlay.kt` | Hour bars, marker and temperature |
| `java/com/biplov/skymere/scene/Digits.kt` | The pixel numerals |
| `java/com/biplov/skymere/scene/SceneMotion.kt` | Dragging, spring, flick and lightning |
| `res/raw/common.glsl` | Shared shader code |
| `res/raw/still.frag` | Sky, land and clouds |
| `res/raw/air.frag` | Stars, birds, smoke and mist |
| `res/raw/print.frag` | Lake, dot pattern and the change of colors |

If another file contains code taken from these, the chatcn License covers that code too. The clips in `docs/media/` and the two widget previews in `res/drawable-nodpi/` show the adapted artwork.

**What this means if you want to reuse something.** The chatcn License lets these parts ship inside a finished app, also one whose source code is public. It does not allow:

- passing them on as a component library, kit, template, theme or block collection,
- publishing them to a registry, except as part of an end product,
- using them to build a product that competes with chatcn,
- presenting them as your own work, or removing the license notice.

This is a summary. The [license page](https://chatcn.dev/docs/license) is what counts. The notice that ships inside the app is [`chatcn_LICENSE.txt`](app/src/main/assets/chatcn_LICENSE.txt).

---

## Font

| Component | License | Copyright |
| :--- | :--- | :--- |
| **Instrument Sans** (`app/src/main/res/font/instrument_sans.ttf`) | [SIL OFL 1.1](app/src/main/assets/instrument_sans_OFL.txt) | 2022 The Instrument Sans Project Authors (https://github.com/Instrument/instrument-sans) |

---

## Data and services

The app asks these services for data while it runs. No data set is included in the source code.

| Service | Used for | License and credit |
| :--- | :--- | :--- |
| [Open-Meteo](https://open-meteo.com/) | Forecast, last year's weather, height of the land, place search | Data under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Weather data by Open-Meteo.com. Values are rounded, and turned into pictures and short sentences. |
| [Copernicus Atmosphere Monitoring Service](https://atmosphere.copernicus.eu/) | Air quality, through Open-Meteo | CAMS ENSEMBLE data provider |
| [GeoNames](https://www.geonames.org/) | Place names, through Open-Meteo's search | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) |
| [GeoJS](https://www.geojs.io/) | City of the internet connection | [Terms of service](https://www.geojs.io/tos/) |

Open-Meteo's free service is for [non-commercial use](https://open-meteo.com/en/terms). If you build something commercial from this code, you need your own arrangement with them.

---

## Libraries in the app

| Component | Maven coordinates | Version | License | Copyright |
| :--- | :--- | :--- | :--- | :--- |
| **Jetpack Compose** | `androidx.compose:compose-bom` (`foundation`, and the `ui`, `animation` and `runtime` libraries it needs) | `2024.09.00` (`1.7.0`) | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) | The Android Open Source Project |
| **AndroidX Activity Compose** | `androidx.activity:activity-compose` | `1.10.1` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) | The Android Open Source Project |
| **AndroidX Lifecycle** | `androidx.lifecycle:*` (needed by the two above) | `2.8.3` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) | The Android Open Source Project |
| **Other AndroidX libraries** | `androidx.core`, `savedstate`, `emoji2`, `profileinstaller`, `graphics-path` and others needed by the ones above | set by the libraries above | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) | The Android Open Source Project |
| **Kotlin Standard Library** | `org.jetbrains.kotlin:kotlin-stdlib` | set by the Kotlin plugin | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) | JetBrains s.r.o. and Kotlin Programming Language contributors |
| **kotlinx.coroutines** | `org.jetbrains.kotlinx:kotlinx-coroutines-core`, `kotlinx-coroutines-android` | `1.7.3` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) | JetBrains s.r.o. and Kotlin Programming Language contributors |

The full Apache-2.0 text is in [`LICENSE`](LICENSE).

## Libraries used only for tests (not in the app)

| Component | Maven coordinates | Version | License |
| :--- | :--- | :--- | :--- |
| **JUnit 4** | `junit:junit` | `4.13.2` | [EPL-1.0](https://www.eclipse.org/legal/epl-v10.html) |
| **JSON in Java** | `org.json:json` | `20261213` | [Public domain](https://github.com/stleary/JSON-java/blob/master/LICENSE) |
| **Robolectric** | `org.robolectric:robolectric` | `4.16.1` | [MIT](https://opensource.org/licenses/MIT) |
| **Compose UI Test** | `androidx.compose.ui:ui-test-junit4` | `1.7.0` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) |
| **kotlinx.coroutines Test** | `org.jetbrains.kotlinx:kotlinx-coroutines-test` | `1.7.3` | [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0) |

## Build tool

The Gradle wrapper (`gradlew`, `gradlew.bat`, `gradle/wrapper/`) is part of [Gradle](https://gradle.org/), under [Apache-2.0](https://www.apache.org/licenses/LICENSE-2.0).
