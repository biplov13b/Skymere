# Privacy

Skymere has no ads, no sign-ups, no analytics and no trackers. It has no server of its own, so nothing is sent to the developer. To show the weather it has to ask a few public services. This page lists all of them.

## What leaves the phone

| Who | What they receive | When |
| :--- | :--- | :--- |
| [Open-Meteo](https://open-meteo.com/), forecast | The position of a city in your list | When you open a city or the city menu, and while the app is in front, if the saved forecast is older than 30 minutes. However recent it is, also when you pull the main page down, and when you open the app again after five minutes or more. For a city in a widget or the live wallpaper, and for the city open in the app if you allow its notifications, also about once an hour in the background, and when you tap the refresh button of a widget |
| Open-Meteo, air quality | The position of the city on screen | The same, if the saved values are older than 3 hours |
| Open-Meteo, land and past weather | The position of the city and of 16 points up to 30 km around it | Once for a new city, to choose its landscape, and again later if that did not work |
| Open-Meteo, place search | The text you type, from the second letter | While you type in the search field. "City I'm in" also looks up the name of the city it found |
| [GeoJS](https://www.geojs.io/) | A request without any text or position. GeoJS works out a rough location from your internet address | When you skip the choice on the welcome page, open the app without a saved city, or tap "City I'm in", and the phone's location is off, not allowed or not found |
| Android's address service, on most phones run by Google | Your location, rounded to about 1 km, to find the name of the city | Only when the phone's location is used, see below |
| [GitHub](https://github.com/) | A request for the newest release of the app | Once a day when you open the app, or again after an hour if that did not work, and when you tap "Check for updates". If you allow notifications, about once a day also while the app is closed. You can switch the daily check, or only the notification, off in Settings. If you choose to download a new version, it comes from GitHub too |

Like every request on the internet, these carry your internet address. They also carry Android's standard description of the phone, such as the model and the Android version. All of them are encrypted (HTTPS).

Links in the app, such as those in About, open in your browser. From there the privacy rules of those websites apply.

## Location

- The app asks for location only when you tap **Use my location** on the welcome page or **City I'm in** in a list of cities. It asks for the approximate location, never the exact one, and never uses it in the background.
- If you say no on the welcome page, you can search for a city instead. If you say no later, the app uses the rough location of your internet connection (GeoJS).
- A widget shows the city you chose for it. The live wallpaper shows the city you chose for it, or the one open in the app. The weather notification and precipitation alerts are about the city open in the app. They never look up where you are.
- If you have allowed location and have no saved city, the app uses it once when it opens, to find your first city.
- The location is rounded to about 1 km. If a known town lies within 40 km, the app saves the position of that town. Otherwise it saves the rounded position.

## What stays on the phone

- Your list of cities and the last forecast and air quality for each. They are in the app's private storage.
- The city of each widget, until you remove the widget, and the city of the live wallpaper if it has one of its own.
- Your settings, which version of the app the last check found, whether you have been told about it, and whether you have seen what is new.
- If you allow notifications: which city the last alert was for and when, and until when the weather notification stays away after you swiped it away.
- Removing a city also deletes its saved weather, at the latest when the app starts the next time. If a widget or the live wallpaper still shows that city, its weather stays.
- Clearing the app's storage or uninstalling the app deletes everything.
- If Android's own backup is switched on, Android may include these files in the backup of your phone.

## What the services keep

That is up to them. See the terms of [Open-Meteo](https://open-meteo.com/en/terms), [GeoJS](https://www.geojs.io/privacy/) and [GitHub](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement).

## Changes and questions

If the app ever sends anything new, this page changes with it, and the history of the file shows how. Questions are welcome in [GitHub Issues](https://github.com/biplov13b/Skymere/issues). For anything you do not want to write in public, use the private way in [SECURITY.md](SECURITY.md).
