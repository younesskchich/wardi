# Building Wardi 1.4

- Package `com.wardi.app`, version `1.4` (`versionCode 5`), minSdk 24, targetSdk 34
- Requirements: JDK 17, Android SDK Platform 34 and Build-Tools 34.0.0, Gradle 8.7, Android Gradle Plugin 8.5.2
- There are no third-party dependencies: the activity uses only the Android framework

## With Android Studio / Gradle

1. Open the `Wardi-1.4` folder in Android Studio, point the Gradle JDK at 17, and let it set the SDK path. From a terminal set `ANDROID_HOME`, or create `local.properties` with `sdk.dir=...`.
2. `./gradlew :app:assembleDebug` for a debug build, `./gradlew :app:assembleRelease` for a release build.
3. To sign a release build, create `keystore.properties` next to `settings.gradle`:

   ```properties
   storeFile=/absolute/path/to/wardi-release.jks
   storePassword=REPLACE_LOCALLY
   keyAlias=REPLACE_LOCALLY
   keyPassword=REPLACE_LOCALLY
   ```

   Without it the release build is unsigned. Never commit the key or `keystore.properties`.

## Without Gradle (how the shipped APK was produced)

The APK in this release was built with the SDK tools directly, no Gradle and no network:

```sh
BT=$ANDROID_HOME/build-tools/34.0.0
AJ=$ANDROID_HOME/platforms/android-34/android.jar

# 1. resources (add package="com.wardi.app" to the manifest first: AGP injects it, aapt2 needs it)
$BT/aapt2 compile --dir app/src/main/res -o out/res.zip
$BT/aapt2 link --auto-add-overlay -o out/base.apk -I $AJ --manifest out/AndroidManifest.xml -R out/res.zip \
  --min-sdk-version 24 --target-sdk-version 34 --version-code 5 --version-name 1.4

# 2. Kotlin -> classes -> dex
kotlinc -jvm-target 1.8 -classpath $AJ -d out/classes app/src/main/java/com/wardi/app/MainActivity.kt
(cd out/classes && zip -qr ../classes.jar .)
java -cp $BT/lib/d8.jar com.android.tools.r8.D8 --lib $AJ --min-api 24 \
  --output out/dex out/classes.jar "$KOTLIN_HOME/lib/kotlin-stdlib.jar"

# 3. package: base.apk + classes.dex at the root + the page under assets/www/
cp out/base.apk stage/app.apk   # aapt2 link adds the resources and the manifest
cp out/dex/classes.dex stage/classes.dex
mkdir -p stage/assets/www && cp app/src/main/assets/www/index.html stage/assets/www/
(cd stage && zip -qX app.apk classes.dex && zip -qX app.apk assets/www/index.html)

# 4. align and sign
$BT/zipalign -f -p 4 stage/app.apk out/app-aligned.apk
$BT/apksigner sign --ks wardi-release.jks --ks-key-alias wardi \
  --out Wardi-1.4.apk out/app-aligned.apk
$BT/apksigner verify --print-certs Wardi-1.4.apk
```

`classes.dex` must sit at the APK root, not in a subfolder, or Android will install the app and then fail to find the activity.

## The signing key

The key used for this build is **not** in this archive. Its certificate SHA-256 is:

```
9520207ad866a30c60f2f099f3622d2c123a19c738cb18da6a798044700fcb09
```

Installing an update over an already-installed Wardi requires the same key, the same `applicationId` and a higher `versionCode`.

## Editing the interface

Everything you see is in `app/src/main/assets/www/index.html`: the palette and layout in the `<style>` block, the screens in the HTML, and the cycle engine, storage and rendering in the `<script>` blocks. The Cairo font is embedded as base64 inside the same file, so the app has no network dependency at all.

## Reminders: what runs where

```
assets/www/index.html      computes the dates, and on every save calls WardiNative.sync(json)
MainActivity.Bridge        writes {lastStart, cycleLength, periodDuration, periodOn, ovOn, dailyOn, lastLoggedISO}
                           plus the pill fields (pillOn, pillPack, pillStart, pillTime, pillMarkedISO)
                           to SharedPreferences "wardi_reminders", then asks ReminderScheduler to sync
ReminderScheduler          one JobScheduler job, id 4201, periodic 6h, persisted; cancelled when every toggle is off
ReminderJobService         runs ReminderEngine: decides period / ovulation / daily / pill, posts one notification per kind per day
BootReceiver               BOOT_COMPLETED + MY_PACKAGE_REPLACED -> ReminderScheduler.sync
Notifier                   four channels (wardi_period, wardi_ovulation, wardi_daily, wardi_pill), PendingIntent back into the app
                           with EXTRA_ROUTE = "home" | "log"
```

The permission is requested only from `Bridge.requestPermission()`, which the page calls when the user switches a reminder on. The result comes back to the page as `Wardi.onPermission(granted)`, and only then does the toggle turn on.

## The honest limits of the reminders

- The job is periodic, not exact. Android may run it late or batch it with other work, so **a reminder can arrive a few hours after the intended moment**. Nothing here promises a minute-accurate alarm, and `SCHEDULE_EXACT_ALARM` was deliberately not used: a wellness reminder does not qualify for the exact-alarm exemption on Android 13+.
- On Xiaomi (MIUI), Huawei and Oppo, background jobs are killed unless the user allows autostart or removes the battery restriction for the app. The app says so in «حسابي».
- If the user never opens the app after installing, the page has never written any dates, so nothing is scheduled. The job only knows what the page last told it.
- The pill reminder uses the same periodic job, so it can arrive hours after the chosen time. It is not an alarm clock, and no exact-alarm permission is requested.
- Declining the notification permission leaves every toggle off; the page shows a line pointing to the system settings.
