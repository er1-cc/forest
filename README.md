# Forest

Forest is an offline-first Android app for your calendar, to-dos, reminders and notes. It has no account and no ads. Internet is used only to check for and download app updates. The interface and notifications work in English and Lithuanian.

## Download

Go to [Releases](https://github.com/er1-cc/forest/releases/latest) and download the latest `Forest-1.17.apk`. Open the file on your Android phone and allow installing apps from your browser or file manager when asked.

For Linux, download `Forest-1.17-x86_64.AppImage`, make it executable and run it. See [Forest for Linux](#forest-for-linux).

## Features

- **Calendar:** dark rounded day tiles, Sunday in red, holiday tiles and event chips, swipe left or right to change month, tap the month title to pick a month and year, day details sheet, agenda view, multi-day and timed events, repeats (every day, every weekday, every week, every 2 weeks, every month, every 3 months, every year, custom intervals such as every 3 days, and chosen weekdays), a week view, optional event colours, and undo after delete.
- **Reminders:** dated to-dos with an optional time, done tick, repeats, lists (tags) and per-item reminder times.
- **Notes:** search, pin, lists (tags), preview with bold, bullets, checkboxes and day links, plus share as text.
- **Global search:** one search finds events, to-dos, notes and holidays with dates. Filter by type and by date.
- **Lithuanian days:** 16 public holidays each year from the Labour Code, Article 123 (12 fixed, Easter Sunday and Monday, Mother's Day, Father's Day) and 28 built-in dates in total with selected national commemorative days. Each holiday can have its own reminder settings.
- **Notifications:** local reminders for events, to-dos and holidays. Each item has a switch, lead times in days or hours, a notification time and "at start" for timed items. Notifications have Done (to-dos) and Snooze 10 min, 1 h or tomorrow 9:00 actions. Alarms are restored after reboot, app updates, time, time zone and date changes.
- **Widgets:** Today (4x2), Today small (2x1), Week (4x2), Month (4x4) and Month small (3x3). Each widget can have a frosted semi-transparent background or a fully transparent one, with auto, light or dark text. The Today widget can show everything, events and holidays, or to-dos only, and has buttons for a new to-do and a new event. The Week and Month widgets can open Today or the Agenda on tap.
- **Look:** starts in the dark Forest theme with black backgrounds, rounded dark cards and green accents. Screens slide and fade when you switch tabs, months and agenda view, list items animate into place, and day tiles and buttons change smoothly. A side menu opens Calendar, Reminders, Notes and Settings. Settings has light, dark and system themes, Material You wallpaper colours on Android 12+, four accent colours (Forest, Ocean, Sunset, Berry), three font styles (default, rounded, serif), and a Monday or Sunday week start for the calendar and month widgets.
- **Quick add:** launcher shortcuts for a new to-do, note or event.
- **Backup:** export all events, to-dos, notes, holiday settings and app settings to one JSON file, then import it on a new phone. You can also export and import calendar files (.ics).
- **App lock:** optional 4-digit PIN when Forest opens.
- **Auto update:** on launch, Forest checks public GitHub Releases for a newer version. If one exists, it shows the release notes, downloads the APK, checks the signing key, and opens the Android installer. The launch check runs at most once a day, and you can choose "Skip this version". You can also tap "Check for updates" in Settings at any time.
- **Sync to PC:** send events, to-dos and notes from the phone to Forest for Linux over the local Wi-Fi network. See [Forest for Linux](#forest-for-linux).

## Forest for Linux

Forest for Linux is a read-only desktop mirror in an AppImage. It shows the calendar, to-dos and notes from your phone. It does not edit them.

1. Run `Forest-1.17-x86_64.AppImage` on your PC (x86_64 Linux with X11 or XWayland).
2. Open the **Sync** page. The app shows the PC address, a 6-digit pairing code and "Listening on port 47821".
3. Connect the phone and the PC to the same Wi-Fi network.
4. On the phone, open Forest → Settings → Sync to PC. Enter the address and the code, then tap **Sync now**. Turn on **Auto sync** to send when Forest opens and after changes.

Each sync replaces the PC data with the phone data. If another device already uses port 47821, the PC app tries the next 9 ports and shows the address it uses. The language on the PC follows the phone language (English or Lithuanian) until you change it with the language button in the sidebar. If your firewall blocks the connection, allow incoming TCP connections to the PC app on your local network.

The PC app saves its data in `~/.local/share/forest-pc` (`forest.json` and `config.json`). Set `FOREST_PC_DATA_HOME` to use another folder. The connection is plain HTTP on the local network only.

On start, Forest for Linux checks GitHub Releases for a newer version. If one exists, a link appears in the sidebar to open the release page.

## Build

Requirements: JDK 17 and Android SDK 36.

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk
./gradlew testDebugUnitTest lintDebug assembleDebug
```

For a signed release build, create `signing/keystore.properties` and the keystore file it points to:

```properties
storeFile=signing/forest-release.jks
storePassword=...
keyAlias=forest
keyPassword=...
```

The whole `signing/` folder is git-ignored. Never commit the keystore or its passwords. Keep a safe copy: updates to the app must use the same key.

```bash
./gradlew assembleRelease
```

The release APK is written to `app/build/outputs/apk/release/app-release.apk`.

### Linux AppImage

Requirements: Linux x86_64, `curl`, `tar` and `ldd`. The script downloads a standalone Python 3.12 runtime, PySide6-Essentials 6.12.1 and appimagetool, then packs them into the AppImage.

```bash
desktop/build_appimage.sh
```

The AppImage is written to `dist/Forest-<version>-x86_64.AppImage`. The build cache stays in `/tmp/forest-linux-build` (override with `FOREST_BUILD_DIR`).

To run from source, install `PySide6-Essentials==6.12.1` and run `python3 -m forest_pc` from the `desktop` folder. Run the tests with `cd desktop && python3 -m unittest discover -s tests`.

## Signing key rule

- The release key lives only in `signing/forest-release.jks` on the build machine and is ignored by git.
- Do not add it to GitHub Actions secrets in a public repository.
- Losing the key means you cannot publish updates under the same signature.

## Permissions

- `POST_NOTIFICATIONS`: show reminder notifications (Android 13+).
- `RECEIVE_BOOT_COMPLETED`: restore alarms after restart.
- `SCHEDULE_EXACT_ALARM`: deliver reminders at the set time (falls back to normal alarms if not allowed).
- `INTERNET`: check public GitHub Releases for app updates and download the update APK, and connect to the Forest for Linux app on your local Wi-Fi network.
- `REQUEST_INSTALL_PACKAGES`: open the Android installer for a downloaded update after you tap Install.

## Project layout

- `app/src/main/java/com/forest/app/data`: Room database, settings, backup format, locale helper.
- `app/src/main/java/com/forest/app/domain`: holiday rules, reminder rules, repeat rules, date formatting, deep links.
- `app/src/main/java/com/forest/app/reminders`: alarm scheduler, receivers, notifications.
- `app/src/main/java/com/forest/app/ui`: Compose screens and editors.
- `app/src/main/java/com/forest/app/widgets`: widget providers, widget config, shared drawing helper.
- `app/src/main/java/com/forest/app/update`: update check, APK download, signature check and installer launch.
- `app/src/test`: unit tests for holiday and reminder logic.
- `.github/workflows/android.yml`: runs tests, lint and a debug build on each push and pull request.
- `desktop/forest_pc`: Forest for Linux app (Python 3, PySide6), store, local sync server, EN/LT strings and UI.
- `desktop/tests`: unit tests for the Linux app store, repeat rules and sync server.
- `desktop/build_appimage.sh`: builds the Linux AppImage with a bundled Python and Qt.
- `dist/`: signed release APKs and the Linux AppImage. The latest ones are also attached to the Releases tab.
