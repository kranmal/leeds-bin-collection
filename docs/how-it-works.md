# How it works

## The data

Leeds City Council publishes two files, with no key needed:

| File | Size | Each line |
|---|---|---|
| [`dm_premises.csv`](https://opendata.leeds.gov.uk/downloads/bins/dm_premises.csv) | about 23 MB | property ID, room, number, street, locality, city, postcode |
| [`dm_jobs.csv`](https://opendata.leeds.gov.uk/downloads/bins/dm_jobs.csv) | about 148 MB | property ID, `BLACK`, `GREEN` or `BROWN`, date as `dd/mm/yy` |

The app reads each file as it downloads and keeps only the matching lines, so neither file is stored on the phone.

- One property's dates are scattered through the second file, so the app can't download just part of it.
- Empty fields in the first file contain null bytes, which are removed before matching.
- If a download stops early, it is rejected. Part of a schedule could hide a collection.
- An update with no coming dates is ignored, and the old dates are kept.

## The code

Everything is in `app/src/main/kotlin/app/binday`:

| File | What it does |
|---|---|
| `Model.kt` | The saved data, and the rules for what's next, due or possibly missed |
| `Lookup.kt` | Downloads and searches the council's files |
| `Background.kt` | Saving, reminders and the weekly update |
| `HomeScreen.kt` | Widgets and the home screen icon |
| `MainActivity.kt` | Setup steps and links to Android |
| `Screens.kt` | The screens, in Jetpack Compose |
| `Look.kt`, `Words.kt` | Colours and drawings; dates and names |

Saved data is a small text file in the app's private storage.

**Reminders** use one alarm at a time, set for the next reminder that's due. Marking a bin as out cancels its reminder.

**Widgets** use standard Android widget layouts. Each one picks the layout that fits its size. They redraw when something changes, at 5pm and at midnight.

**The icon:** Android doesn't let an app run when it's installed or place its own icon, so the app asks the first time it's opened.

## Tests

```
./gradlew testDebugUnitTest
```

These run on your computer without a phone. They use each screen, press the buttons on a widget and a notification, and save pictures to `app/build/screens`.

One extra test uses the council's live files and downloads about 170 MB. It is skipped unless you set `LIVE_ADDRESS` to a postcode and the start of an address, exactly as the app shows it:

```
LIVE_ADDRESS="LS1 1UR|1 Example Street" ./gradlew testDebugUnitTest
```
