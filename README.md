# Leeds Bin Collection

An Android app that tells you which bin goes out next in Leeds, reminds you the night before, and shows it on your home screen. There is also an [iPhone version](#iphone-version) that you build yourself.

Enter your postcode, choose your address, and it loads your own collection dates from Leeds City Council's open data. There is no account, API key or server.

**This is an unofficial app. It isn't made or endorsed by Leeds City Council.**

| Choose your address | Next bin | Calendar | Dark mode |
|:---:|:---:|:---:|:---:|
| ![List of addresses for a postcode](docs/setup.png) | ![Black bin tomorrow, with a button to mark it as out](docs/next.png) | ![January with collection days coloured by bin](docs/calendar.png) | ![The next bin screen in dark mode](docs/dark.png) |

| Which bin? | Missed bin | Reminders and widgets |
|:---:|:---:|:---:|
| ![Searching for glass](docs/sort.png) | ![Link to report a missed bin](docs/missed.png) | ![Reminder times and widget buttons](docs/reminders.png) |

![Home screen widgets in four sizes](docs/widgets.png)

*Made-up address and dates, drawn by the app's automatic tests.*

## Features

- **Your own dates** for black, green and brown bins, found by postcode and address
- **Reminders** the night before, at 6am on the day, or both, with an "I've put it out" button
- **Three home screen widgets:** next bin, next bin with a button, and next bin with the ones after it
- **Calendar** coloured by bin
- **Which bin?** search for common items
- **Missed bins:** a link to the council's report form, from 5pm on collection day
- Light and dark mode

## Install

You need Android 8.0 or newer.

1. On your phone, open the [latest release](https://github.com/kranmal/leeds-bin-collection/releases/latest) and download the `.apk` file.
2. Open the downloaded file. Android will ask you to allow installs from your browser or files app, because this isn't from the Play Store.
3. Tap **Install**. Android may offer to scan the app first.

The app doesn't update itself. To update, install the newer `.apk` over the old one, and your address and settings are kept.

## Build it yourself

You need JDK 17 and the Android SDK (platform 37).

**Mac or Linux:**

```
git clone https://github.com/kranmal/leeds-bin-collection.git
cd leeds-bin-collection
./gradlew assembleRelease
```

**Windows:** use `.\gradlew.bat assembleRelease` instead. If the folder's path is very long, use `.\build.ps1`, which builds in a short temporary folder.

If the build can't find the Android SDK, set `ANDROID_HOME` to its folder.

This makes `app/build/outputs/apk/release/app-release.apk`. Copy it to your phone and open it. It is signed with your computer's debug key, which is fine for your own phone but not for Google Play. Android won't install your own build over the ready-made one, or the other way round, unless you uninstall the first. That removes your saved address.

## iPhone version

The `ios` folder holds a separate iPhone app, written in Swift, with the same screens, reminders and three widgets. There is no ready-made download, so you need a Mac with Xcode, and an iPhone with iOS 18 or newer.

1. Open `ios/LeedsBins.xcodeproj` in Xcode.
2. For both targets, **LeedsBins** and **BinWidget**, open **Signing & Capabilities** and choose your team.
3. In the project's build settings, change `APP_ID` to a name of your own, such as `com.example.leedsbins`. Apple lets only one team use each name.
4. On the iPhone, turn on **Settings > Privacy & Security > Developer Mode**.
5. Connect the iPhone, choose it at the top of the Xcode window and press **Run**.

With a free Apple account, the app stops opening after 7 days until you run it from Xcode again.

To add a widget, touch and hold the home screen, then tap **Edit > Add Widget** and search for Leeds Bins.

`ios/test.sh` tests the app's logic on a Mac.

## Use it

1. Enter your postcode and choose your address. The first download is about 150 MB, so use Wi-Fi. The app asks before using mobile data.
2. Check the dates and save.
3. Allow notifications if you want reminders.
4. To add a widget, open the **Reminders** tab and choose one under **Home screen**.

The app offers to add its icon to your home screen the first time you open it.

## Limits

- The council's data runs about three months ahead. Brown bin dates may be missing over winter.
- The council publishes one list for the whole city, which is why the download is large. After setup, it updates weekly on Wi-Fi only.
- Reminders, and the change from "tomorrow" to "today" on widgets, can come a few minutes late. This saves battery.
- The app can't send a missed bin report itself. It opens the council's form.
- The "Which bin?" list is a short, hand-written guide. Check the council's website if you aren't sure.

If a date looks wrong, use the [council's own checker](https://www.leeds.gov.uk/bins-and-recycling/check-your-bin-day).

## Status

This is an early version. It has automatic tests, and it has been installed on a Pixel 9a, where the small widget was checked. The other two widgets, the weekly update and reminder timing still need more testing on real phones.

The iPhone version has been installed on an iPhone 17. Its screens and widgets were checked in Apple's simulator. Reminders arriving and the weekly update haven't been checked yet.

## Privacy

- Your postcode and address stay on your phone. The app downloads the whole city's list and searches it there.
- The council's server sees an ordinary file download.
- There are no adverts or analytics, and the saved address is left out of phone backups.

## How it works

See [How it works](docs/how-it-works.md) for the data, the code and the tests.

## Credits

Contains public sector information from [Leeds City Council](https://datamillnorth.org/dataset/household-waste-collections-ep6lz), licensed under the [Open Government Licence v3.0](https://www.nationalarchives.gov.uk/doc/open-government-licence/version/3/).

## Licence

The code is under the [MIT licence](LICENSE). The council's data has its own licence, above.
