<h1 align="center">Skymere</h1>

<p align="center">
  <strong>An Android weather app with a pixel-art scene you can drag through the day.</strong><br />
  Free. No ads, no sign-ups, no tracking.
</p>

<p align="center">
  <a href="https://github.com/biplov13b/Skymere/releases"><strong>Download APK</strong></a>
  &nbsp;·&nbsp;
  <a href="https://github.com/biplov13b/Skymere/issues">Report an issue</a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-13%2B-3DDC84?logo=android&logoColor=white" alt="Android 13 or later" />
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin and Jetpack Compose" />
</p>

<p align="center"><sub>Support for Android 10, 11 and 12 is coming in the next update.</sub></p>

<p align="center">
  <img src="docs/media/day.webp" width="270" alt="A finger drags along the hour bars in Mumbai. The sky goes from night through sunrise, noon and sunset back to night, and the temperature follows." />
  <img src="docs/media/week.webp" width="270" alt="A swipe up in Paris brings the next 7 days and the detail tiles. Tapping Saturday turns the scene to heavy snow." />
  <img src="docs/media/city.webp" width="270" alt="A tap on the city name opens the menu, and the scene changes from Mumbai to Tokyo to New York." />
</p>

<p align="center">
  <sub>Drag through the day &nbsp;·&nbsp; Swipe up for the week &nbsp;·&nbsp; Tap the name to change city</sub>
</p>

<p align="center">
  <img src="docs/media/wallpaper.webp" width="270" alt="A city is chosen for the live wallpaper, with a look at black and white. Then the home screen goes through the day in New York, from morning snow through sunset to a clear night." />
  <img src="docs/media/alerts.webp" width="270" alt="An alert says that rain is likely from 2 pm. The notifications are pulled down, the quiet one with the weather now is opened, and a tap on the alert opens the app, where a finger drags on to the rain." />
  <img src="docs/media/grey.webp" width="270" alt="Black and white is switched on in the settings. The page and the scene behind it turn to shades of grey." />
</p>

<p align="center">
  <sub>Live wallpaper &nbsp;·&nbsp; Alerts before rain and snow &nbsp;·&nbsp; Black and white</sub>
</p>

<p align="center">
  <img src="docs/media/widgets.webp" width="363" alt="A finger taps the button on the large widget and the day in Mumbai moves on hour by hour, then returns to the present. Below it the small widget shows Paris, Tokyo and New York." />
</p>

<p align="center">
  <sub>Two home screen widgets</sub><br />
  <sub>Recorded from the app with made-up weather. The home screen and the pulled down notifications around it are drawn.</sub>
</p>

---

## What it is

Skymere shows the weather as a small pixel-art picture. It changes with the city, the weather and the hour. Drag across the 24 hour chart, and the sun, the sky, the rain and the temperature follow your finger.

## Features

- **A picture for each place.** Every city gets its own scene, shaped by facts about it such as height, sea, yearly rain and country. The same place keeps its look until you change it. More cities get artwork of their own over time: [ask for yours](https://github.com/biplov13b/Skymere/issues/new?template=city_request.yml).
- **Change scene.** Every city has four scenes to choose from. Tap the city name, then "Change scene". Widgets and the live wallpaper show the one you choose.
- **Drag through the day.** Move sideways on the picture or the chart. Shortly after you let go, the scene returns to the present hour. While the next 7 days are open, it stays on the hour you chose.
- **Fresh weather.** Pull the main page down to check right away. The app also checks by itself when you open it after a few minutes, and the present hour follows the weather every 15 minutes.
- **Real light.** Day and night follow the sunrise and sunset of the place, including places where the sun stays up or down all day.
- **The next 7 days.** Swipe up for low, high and chance of rain. Tap a day to see it in the scene.
- **Details for the chosen hour.** Rain, wind, feels like, humidity, UV, sunrise and sunset, air quality, visibility and moon.
- **City menu.** Tap the city name to search, switch, sort or remove cities. "City I'm in" finds your city for you.
- **Two widgets.** A large one with buttons for the hour before and after, which can be made larger, and a small one with the weather now. Each asks for its city when you place it.
- **Live wallpaper.** The moving scene on your home screen, for the city you open in the app or one of its own, in color or in black and white. It can show the temperature on the home screen, never on the lock screen. Set it up in the app's settings or in your phone's list of live wallpapers.
- **Weather notification.** The weather now in one quiet line, and the next rain when you open it. It makes no sound and is not on the lock screen. Swipe it away and it comes back the next morning. To turn it off for good, hold it and use Android's own switch.
- **Precipitation alerts.** One notification about an hour before rain, snow or a thunderstorm is likely, if you switch them on in the settings.
- **Black and white.** One switch turns the whole app and its widgets to shades of grey.
- **Settings.** Units, the look, notifications, About and a check for new versions.
- **Works with what it has.** The last forecast stays on the phone and is shown when there is no internet.
- **Phones and tablets**, upright or on their side. The app follows Android's "remove animations" setting and has descriptions for screen readers.

The app is in English.

## Install

1. Open [**GitHub Releases**](https://github.com/biplov13b/Skymere/releases) and download the newest `Skymere-<version>.apk`.
2. If you like, check it against the `.sha256` file next to it.
3. Open the APK on **Android 13 or newer** (Android 10, 11 and 12 are coming in the next update) and approve the installation.

A new version installs over the old one and keeps your cities.

## Privacy

There are no ads, sign-ups, analytics or trackers, and the app has no server of its own. To show the weather it sends the position of your chosen cities to Open-Meteo. [PRIVACY.md](PRIVACY.md) lists every service the app talks to and what each one receives.

## Build

You need JDK 17 and the Android SDK with platform 36. No API key is needed.

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

On Windows, use `gradlew.bat`. The first test run downloads Android files for Robolectric. More in [CONTRIBUTING.md](CONTRIBUTING.md).

## Credits

- **Scene:** adapted from [Pixel weather](https://chatcn.dev/docs/components/pixel-weather) by Aaditya Chowdhury, part of chatcn. The lake, light, weather effects, numerals and drag behavior come from there.
- **Weather and land data:** [Open-Meteo.com](https://open-meteo.com/), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)
- **Air quality:** [Copernicus Atmosphere Monitoring Service](https://atmosphere.copernicus.eu/), CAMS ENSEMBLE data provider, through Open-Meteo
- **Place names:** [GeoNames](https://www.geonames.org/), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)
- **City of your internet connection:** [GeoJS](https://www.geojs.io/)
- **Font:** [Instrument Sans](https://github.com/Instrument/instrument-sans), SIL Open Font License 1.1

You can support development on [Ko-fi](https://ko-fi.com/biplov13b).

## License

The source code is public, but two licenses apply:

- **The app's own code and artwork** are under the [Apache License 2.0](LICENSE).
- **The parts adapted from chatcn** stay under the [chatcn License](https://chatcn.dev/docs/license), which is not an open source license. The Apache License does not cover them. You may not pass them on as a component kit, template or theme, publish them to a registry except as part of an end product, use them to build a competing product, or present them as your own work.

[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) names the adapted files and lists all other material. See also [NOTICE](NOTICE).
