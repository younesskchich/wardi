<div align="center">

# وردي · Wardi

**A calm Arabic (RTL) cycle tracker: cycle and ovulation predictions, a daily log, and reminders, all on the phone.**

No account, no ads, and no network permission at all.

[![Latest release](https://img.shields.io/github/v/release/younesskchich/wardi?label=release&color=d6336c)](https://github.com/younesskchich/wardi/releases/latest)
[![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)](#install)
[![APK](https://img.shields.io/badge/APK-789%20KB-d6336c)](#download)
[![No network](https://img.shields.io/badge/no%20network-no%20ads-d6336c)](#privacy)

</div>

### Download

| | File | Size |
| --- | --- | --- |
| **Signed APK** | [Latest release](https://github.com/younesskchich/wardi/releases/latest) | 789 KB |

Needs Android 7.0 or newer. Current version **1.4** (versionCode 5).

> [!NOTE]
> The app ships only from this repository's Releases page. The APK is signed, and it needs no account and no root.

## Screenshots

| Home | Calendar | Daily log |
| --- | --- | --- |
| ![Home](docs/screenshots/home.png) | ![Calendar](docs/screenshots/calendar.png) | ![Daily log](docs/screenshots/daily-log.png) |
| The cycle ring with the phase and the countdown, the week strip, and today's tip | Period days, the fertile window, the ovulation day, and a badge on the days you saved a log | The full tracking screen: flow, mood, symptoms, water, weight, temperature, sleep and a note |

| Tips | Welcome |
| --- | --- |
| ![Tips](docs/screenshots/tips.png) | ![Welcome](docs/screenshots/welcome.png) |
| The ten articles in four filterable categories | The first screen: the greeting, the illustration and the way in |

These are renders of the app's own page at 393 px wide, not captures from a physical phone.

## Features

- **Cycle and ovulation prediction** — you enter the first day of your last period, the cycle length (21 to 40 days, 28 by default) and the period length (2 to 10 days, 5 by default). The ovulation day is the cycle length minus 14, the fertile window is the five days before it plus the day itself, and the four phases (period, follicular, ovulation, luteal) are worked out from those dates for any month you open, past or future.
- **Home** — a week strip, the cycle ring with the current phase and the countdown to ovulation, quick mood and symptom chips, and a tip for the phase you are in.
- **Daily log** — the full tracking screen: seventeen cards for bleeding, mood, symptoms, sex drive, discharge, an ovulation test, activity, other factors, water, weight, basal temperature, sleep, medication and a free note, saved per date and editable or deletable for any day.
- **Bleeding** — «لا شيء» and «تبقي» alongside خفيف، متوسط and غزير, so a day with no bleeding or with only spotting is recorded properly.
- **Fuller lists** — eighteen moods, twenty-three symptoms (the digestion card shares the same record, so a chip picked in either shows in both) and nine discharge types.
- **Sensitive cards hidden by default** — sex drive and discharge start collapsed behind an «إظهار» control, and the choice is remembered for the session only.
- **Weight and temperature charts** — weight in kg and basal temperature in °C («كغ» and «م°»), each with a small line chart of the last saved values, opened from the card itself.
- **Protection method** — a «وسيلة الحماية» row inside the hidden relation card, always available and with no switch to turn on: حبوب منع الحمل، واقي، لولب، حقن، أخرى، or «لا أستعمل حبوب», recorded for that day.
- **Contraceptive pill pack, optional** — the pack card and its reminder are off by default. Switch them on in the settings and set the pack type (21 pills plus 7 break days, or 28 continuous), the start date of the current pack and a daily reminder time.
- **Pill card** — when the section is on, the first card in the daily log shows the pack day or «نهار راحة», a progress bar for the pack, how many pills are left, how many days until the break, how many you marked «نسيتها» in this pack, two buttons («خديت الحبة» and «نسيتها», or «نهار راحة» on a break day, tap again to undo) and the last seven days as small circles: green taken, red missed, blue break, dashed unmarked.
- **Pill markers in the calendar** — a small sky square under a day marked taken and an amber one under a day marked missed, next to the log dot and never on top of it.
- **Calendar** — a month grid with the period days, the fertile window, the ovulation day and a badge on the days you logged, plus a line under it with the next fertile window and ovulation date.
- **Tips** — ten short articles in four categories: nutrition, movement, pain and mental.
- **Reminders** — three toggles: two days before the expected period, on the ovulation day, and a nudge if nothing was logged today, plus the daily pill reminder once the pill section is on. Each one is also a real system notification, not only a line inside the app.
- **History and analytics** — how many cycles you have logged and your average cycle length.
- **App lock** — an optional 4-digit PIN that covers the screen when the app opens and when it comes back from the background.
- **Arabic, right to left** — the whole interface, with the Cairo font embedded in the app.

## What it doesn't do

- **The notifications have not been seen firing on a physical phone.** The whole chain is wired and the code paths are there, but nobody has watched a notification arrive on a real device yet, so treat the first week of reminders as a test.
- **A reminder can arrive late.** The job that checks the dates is periodic, and Android batches background work, so a reminder can land a few hours after the moment it was meant for. No exact-alarm permission is requested: a wellness reminder does not qualify for it on Android 13 and newer.
- **That includes the pill reminder.** It runs on the same periodic job with its own notification channel, so it can arrive hours after the time you set, it needs the notification permission to show at all, and on Xiaomi, Huawei and Oppo it may not arrive unless you allow autostart for the app.
- **Some phones stop the background work entirely.** Xiaomi (MIUI), Huawei and Oppo kill background jobs unless you allow autostart or remove the battery restriction for the app. The app says so on the settings tab.
- **It only knows what it was last told.** If you never open the app after installing, no dates have been saved, so nothing is scheduled.
- **The predictions are arithmetic, not medicine.** They are counted from the dates you enter. They are not a diagnosis, and they are not a method of contraception.
- **No sync, no export, no account.** Everything lives in the app's local storage on that one phone; uninstalling the app deletes it.
- **The PIN is a privacy screen, not encryption.** It hides the app from someone holding your phone; the data file behind it is ordinary app-private storage.
- **Arabic only.** There is no English interface.

## Install

1. Download the APK from [the latest release](https://github.com/younesskchich/wardi/releases/latest).
2. Open the file. If Android asks to allow installs from unknown sources, allow it once.
3. That's it. Android 7.0 or newer.

## Build from source

```bash
git clone https://github.com/younesskchich/wardi.git
cd wardi
echo "sdk.dir=/path/to/Android/sdk" > local.properties   # or set ANDROID_HOME
./gradlew :app:assembleDebug      # debug APK in app/build/outputs/apk/debug/
./gradlew :app:assembleRelease    # signed only when keystore.properties is present
```

Needs JDK 17, Android SDK platform 34 and build-tools 34.0.0 (the project uses Gradle 8.7 and Android Gradle Plugin 8.5.2), and there are no third-party dependencies: the activity uses only the Android framework. To sign a release build, put a `keystore.properties` next to `settings.gradle` with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`; without it the release build is unsigned. Shipping an update over an existing install needs the original signing key: a build signed with a different key is refused as an update. [BUILD.md](BUILD.md) has the signing steps, the certificate fingerprint, and the exact SDK-tools commands used to produce the APK in this release.

## Privacy

- **No `INTERNET` permission.** The app cannot reach a server even by accident; there is nothing to send and nowhere to send it.
- The app declares two permissions, both for reminders: `POST_NOTIFICATIONS` (asked from the settings tab at the moment you switch a reminder on, with one line explaining why, and the toggle stays off if you decline) and `RECEIVE_BOOT_COMPLETED` (to re-register the reminder job after a restart or an update).
- Your cycle dates, logs, notes and the PIN live in the WebView's local storage on the phone. The page is served from `https://appassets.androidplatform.net/assets/www/index.html` through `shouldInterceptRequest` rather than `file://`, because local storage needs a real origin; every other request is refused inside `MainActivity`.
- `allowBackup="false"`, so the system does not copy the app's data into a device backup.
- No analytics, no crash reporting, no ads, no account, no third-party SDK.

There is no LICENSE file in this repo: the source is published to be read and understood, and the rights stay with the author.

<details>
<summary><b>Technical notes</b></summary>

- Package `com.wardi.app`, version 1.4 (versionCode 5), minSdk 24 (Android 7.0), targetSdk 34, `supportsRtl="true"`.
- The whole interface is one file: `app/src/main/assets/www/index.html` — the design system, the screens, the cycle engine and the storage. The Cairo font is embedded in it, which is why the APK is about 780 KB.
- `app/src/main/java/com/wardi/app/MainActivity.kt` is a single WebView activity that serves that file and exposes one JavaScript bridge. `Reminders.kt` holds the scheduling side.
- Reminder chain: on every save the page writes the cycle dates through the bridge; `MainActivity.Bridge` stores them in `SharedPreferences` (`wardi_reminders`) and asks `ReminderScheduler` to sync; `ReminderScheduler` keeps one `JobScheduler` job (id 4201, periodic, at most every 6 hours, `setPersisted(true)`) and cancels it when every toggle is off; `ReminderJobService` runs `ReminderEngine`, which decides which of the three reminders is due and posts at most one of each per day; `Notifier` posts on three separate channels (`wardi_period`, `wardi_ovulation`, `wardi_daily`) and opens the app on the right tab; `BootReceiver` re-registers the job on `BOOT_COMPLETED` and `MY_PACKAGE_REPLACED`.
- Cycle maths runs on `Date.UTC` day numbers, so month ends, year ends and leap years are safe; the phase is derived, never stored.
- The signing key used for the released APK is not in this repository. Its certificate SHA-256 is `9520207ad866a30c60f2f099f3622d2c123a19c738cb18da6a798044700fcb09`.

</details>
