# Lite Home

A small, dark, glass-styled Android launcher built around one idea: a huge clock that sits behind your wallpaper.

Package `com.lite.launcher` · Android 10+ (minSdk 29) · current version **0.22**

## What it does

**Home screen**
- Giant clock in three styles (Stacked, Inline, Joined), ten fonts, adjustable size and position, 12 or 24 hour, several date formats.
- Glass cards: Battery (swipe to flip to a Flashlight), Bluetooth (swipe to flip to Do Not Disturb) and a music card with an equaliser.
- Search bar, dock with 3 to 6 icons, and an A to Z letter strip on the right.
- Rearrange dock mode: icons wiggle, drag to reorder.
- Fade-in ripple when you come back home (can be turned off).

**Drawer and search**
- A to Z drawer with letter shadows, haptic ticks and an optional auto-open when only one app matches.
- Type a sum in search (`12*8`) and it answers; tap to copy.
- Hide apps, rename apps, a marker on newly installed apps.

**Clock gestures** (off by default, under the clock settings)
- Drag the hours or minutes up and down to set an alarm.
- Hold two fingers on the clock and the phone buzzes the time.
- Tap the time for the Clock app, the date for Calendar, double-tap empty space to lock the screen.

**Look**
- Icon styles (shape, plate, tint, rim, shine) over the bundled Lawnicons glyph set, plus your own icon images per app.
- Backup and restore of all settings, wallpaper and custom icons to one zip.

## Install

1. Open the **Actions** tab, choose **Build APK** and press **Run workflow**.
2. When it turns green, open the run and download the artifact. It contains `app-debug.apk`.
3. Install it, then set Lite Home as your default launcher from the in-app menu (hold empty space, then **Default launcher**).

Upload the project as `LiteLauncher.zip` in the repository root. The workflow unpacks that file, adds the wallpaper images and builds.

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

## Known limits

- OPPO / ColorOS draws its own animation when you swipe out of an app, and that lag cannot be changed from a third-party launcher.
- Apps hidden in the phone's own Settings may stay invisible to every launcher, depending on how the system hides them.
- Built and tested on one phone (OPPO A78 5G, ColorOS 15). Other devices may behave differently.

## Credits

- Icon glyphs: [Lawnicons](https://github.com/LawnchairLauncher/lawnicons). Please check their repository for the licence.
- Clock fonts: Bebas Neue, Anton, Archivo Black, DM Serif Display, Space Mono, Bungee, Italiana, Michroma and Rubik Mono One, all under the SIL Open Font License (licence texts are bundled in the app's `assets/FONT_LICENSES.txt`).
