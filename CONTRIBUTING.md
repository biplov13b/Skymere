# Contributing to Skymere

Thank you for your interest in **Skymere**. This page explains how to report problems, build the app and send changes.

## Bugs and ideas

- **Bugs:** open a [bug report](https://github.com/biplov13b/Skymere/issues/new?template=bug_report.yml). A screenshot helps a lot. Issues are public, and the city name can show where you live, so cover it if you prefer.
- **Ideas:** open a [feature request](https://github.com/biplov13b/Skymere/issues/new?template=feature_request.yml).
- **Security or privacy problems:** do **not** open an issue. Follow [SECURITY.md](SECURITY.md).

For a change to the look or motion of the app, please open an issue before you write code, so the direction is agreed first.

## Building

You need:

- **JDK 17**
- **Android SDK** with platform 36 and Build-Tools `36.0.0`
- Gradle `9.3.1` comes with the included wrapper (`./gradlew`, or `gradlew.bat` on Windows)

There are no API keys to set up.

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

One test class:

```bash
./gradlew :app:testDebugUnitTest --tests com.biplov.skymere.SceneTest
```

- The first test run downloads Android files for Robolectric. If that download fails, the tests did not run. That is not the same as passing.
- Ordinary tests use saved answers and never call the weather service. `LiveCheck` does, and only runs when the environment variable `LIVE` is `1`. Please use it sparingly.
- Without a release key, `:app:assembleRelease` signs with your own debug key. Never commit a keystore or a password.

## Where things are

Everything is under `app/src/main/`. Kotlin files are in `java/com/biplov/skymere/`.

| Folder | What is in it |
| :--- | :--- |
| `art/` | The land: lake, cities and landscapes, and how a place gets its look |
| `scene/` | Layout, hours and light, dragging, bars and numerals. No Android types, so it can be tested on a computer |
| `gl/` | Drawing with OpenGL ES 3.0 |
| `data/` | Places, forecast, air quality, moon, requests and saved files |
| `ui/` | Screens in Jetpack Compose |
| `widget/` | The home screen widgets and the page that asks for their city |
| `update/` | The check for new versions on GitHub, the download and its safety checks |
| `res/raw/` | Shaders |

## Rules for changes

- **Pixels for the picture, normal shapes for the app.** The scene, the temperature and the weather icons are pixel art. Text, menus and buttons are smooth.
- **Whole pixels only.** The scene is drawn small and enlarged by a whole number, never blurred by scaling.
- **Dragging must stay smooth.** Avoid work and new objects in code that runs every frame.
- **Never invent weather.** A missing value is shown as missing, not as zero.
- **Keep it private.** No analytics, no trackers, no keys. If a change sends or stores something new, update [PRIVACY.md](PRIVACY.md) in the same pull request.
- **Keep it usable.** Everything that can be tapped needs a description for screen readers, and the app must work with animations removed.

## Licenses

Two licenses apply in this repository, see [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

- Your contributions to the app's own code are under the [Apache License 2.0](LICENSE).
- Some files are adapted from chatcn and stay under the [chatcn License](https://chatcn.dev/docs/license). You can improve them here, as part of this app. Keep the notice at the top of each file, and do not move that code into a separate library or kit.
- Only add artwork, fonts, data or code that you made or that may be used here, and list it in `THIRD_PARTY_NOTICES.md`.

## Pull requests

1. Fork the repository and make a branch from `main`.
2. Keep to one change per pull request.
3. Build the app and run the tests.
4. Open the pull request against `main` and fill in the template. Add before and after pictures if anything looks different.
