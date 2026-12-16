# Lite Home

A small, dark, glass-styled Android launcher built around one huge clock, flip cards and a fast A to Z drawer.

![Lite Home](Docs/lite-home-hero.png)

Package `com.lite.launcher` · Android 10+ (minSdk 29) · current version **0.29**

## Download

**[Download the latest APK](../../releases/latest)** (open the link, then tap `LiteHome.apk` under Assets).

No account is needed to download it. The APK is not on the Play Store, so Android will ask you to allow the install (steps below).

## First launch

The first time you open Lite Home you get a short story-style setup: big animated slides that walk through the clock, icons, dock, home screen, drawer and permissions, with the real controls on each slide. It ends with a loading screen that lifts to reveal your home screen. You can run it again any time from the menu (Run setup again).

## Screenshots

![Home, clock settings and menu](Docs/lite-home-trio.png)

## Install on your phone

1. Download `LiteHome.apk` from the [latest release](../../releases/latest) on your phone.
2. Open the file. If Android says it cannot install apps from this source, tap **Settings** and allow it for your browser or file manager, then go back and tap **Install**.
3. If Play Protect warns about an unrecognised app, tap **More details**, then **Install anyway**.
4. Open Lite Home and set it as your default launcher: hold empty space, then tap **Default launcher** and choose Lite Home.
5. Optional: give it the permissions in the table below for the music card and the Do Not Disturb card.

**Updating:** from 0.24 on, Lite Home checks GitHub for new releases and shows an **Update** banner above the cards. You also get a notification when a release is out. Tap the banner and the app downloads the new APK and installs it over itself, keeping all your settings (Android asks you to allow installs from Lite Home once, and to confirm each update).

**Moving to 0.24 from an older build is the one time you need to start fresh:** older builds were signed with a different key, so Android will refuse to install over them. Back up first (menu, Backup & restore, Save backup file), uninstall the old version, install 0.24, then restore the backup from the same menu.

**Going back to your old launcher:** Settings, then Apps, then Default apps, then Home app.

## What it does

**Home screen**
- Giant clock in three styles (Stacked, Inline, Joined), ten fonts, adjustable size and position, 12 or 24 hour, several date formats.
- Glass cards: Battery (swipe to flip to a Flashlight), Bluetooth (swipe to flip to Do Not Disturb), Wi-Fi, Calculator, Battery saver, Location, and a music card with an equaliser.
- Search bar, dock with 1 to 3 rows (stacked or swipeable), and an A to Z letter strip on the right.
- Rearrange dock mode: icons wiggle, drag to reorder.
- Wave reveal ripple when you come back home (can be turned off).

**Drawer and search**
- A to Z drawer with letter shadows, haptic ticks and an optional auto-open when only one app matches.
- Type a sum in search (`12*8`) and it answers; tap to copy.
- Cloned and work-profile apps are listed too, marked (clone). This depends on how your phone exposes them.
- Hide apps, rename apps, a marker on newly installed apps.

**Clock gestures** (off by default, under the clock settings)
- Drag the hours or minutes up and down to set an alarm.
- Hold two fingers on the clock and the phone buzzes the time.
- Tap the time for the Clock app, the date for Calendar, double-tap empty space to lock the screen.

**Look**
- Icon styles (shape, plate, tint, rim, shine) over the bundled Lawnicons glyph set, plus your own icon images per app.
- Backup and restore of all settings, wallpaper and custom icons to one zip.

## First run

- **Hold empty space** on the home screen to open the Lite Home menu. Hold the clock to change its size, position and style.
- **Hold a card** to choose what appears on its front and back faces.
- **Music card:** tap "Enable music card" and turn on notification access for Lite Home.
- **Do Not Disturb card:** tap it once to grant Do Not Disturb access.

## Permissions

| Permission | Why |
|---|---|
| Notification access | Lets the music card read the current song |
| Do Not Disturb access | Lets the Do Not Disturb card turn it on and off |
| Accessibility service (optional) | Only used to lock the screen on double-tap |
| Query all packages | Finds every launchable app, including ones the system hides from launchers |
| Bluetooth | Toggles Bluetooth from the card |
| Vibrate | Haptics and the buzz-the-time gesture |
| Set alarm | Alarms made by dragging the clock digits |
| Delete packages | Uninstall from the app menu |
| Ignore battery optimizations | Optional, helps the launcher stay alive |

`targetSdk` is 32 on purpose: newer targets stop apps switching Bluetooth directly.

## Troubleshooting

**"For your security, this setting is currently unavailable" when turning on notification access.** Android blocks some settings for apps that are not installed from the Play Store. Open Settings, then Apps, then Lite Home, tap the three dots at the top right and choose **Allow restricted settings**. Then try notification access again. If that menu item is missing, try the notification access switch once, then look at the three dots again.

**Lite Home is not offered as a default launcher.** Hold empty space, tap **Default launcher**, and pick Lite Home from the list.

**Some apps are missing.** Apps hidden in the phone's own Settings may stay hidden. Apps hidden inside Lite Home can be shown again from its app menu.

## Known limits

- OPPO / ColorOS draws its own animation when you swipe out of an app, and that lag cannot be changed from a third-party launcher.
- Apps hidden in the phone's own Settings may stay invisible to every launcher, depending on how the system hides them.
- Built and tested on one phone (OPPO A78 5G, ColorOS 15). Other devices may behave differently.

## Build it yourself

1. Clone or fork this repository:
   ```bash
   git clone https://github.com/Blancedex/Lite-Home.git
   ```
2. Open the project in Android Studio or build directly with Gradle:
   ```bash
   ./gradlew assembleDebug
   ```
3. You can also trigger the **Build APK** workflow in the **Actions** tab to compile `app-debug.apk` and publish it to the **latest** release.

## Development & License

- Built with AI assistance for code generation, refactoring, and debugging alongside manual architecture design, UI styling, and on-device testing.
- Licensed under the [MIT License](LICENSE).

## Credits

- Icon glyphs: [Lawnicons](https://github.com/LawnchairLauncher/lawnicons), under the Apache License 2.0 (the licence text is bundled in the app's `assets/LAWNICONS_LICENSE.txt`).
- Clock fonts: Bebas Neue, Anton, Archivo Black, DM Serif Display, Space Mono, Bungee, Italiana, Michroma and Rubik Mono One, all under the SIL Open Font License (licence texts are bundled in the app's `assets/FONT_LICENSES.txt`).
