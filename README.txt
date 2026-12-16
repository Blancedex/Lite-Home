Optional: wall_bg.jpg in the GitHub repo root = default wallpaper.
Hold the clock: size/position sliders, style, font, date, 12/24h.
Hold empty space: wallpaper, default launcher, icon style (shape, plate, logo color), dock, search bar, keep alive.
Tap the search bar: opens Google search. Menu entry "Default launcher" opens the Default home app screen.
Hold a dock icon: change that icon or the app. Hold the music card: choose music apps.

App drawer: an A-Z strip sits on the right edge. Drag along it: the strip bends toward your finger, the home blurs,
and that letter's apps show on the left. Star = your dock apps (lift there to go home), the dot at the bottom = Lite Home menu.
Lift your finger on a letter and the full list stays open (back or swipe down closes it); the round button searches apps.

Credits: stock glyphs for system apps come from Lawnicons (https://github.com/LawnchairLauncher/lawnicons), Apache-2.0.
The licence text is in app/src/main/assets/LAWNICONS_LICENSE.txt.

Hold an app in the drawer: App info, Uninstall, and per-app icon approach (Auto, Layer, Grayscale, Stock glyph, Original, Letter, Own image) plus logo size.

Battery saver: tapping the Battery card opens the Battery saver settings page. To make it toggle directly, run once (adb or Shizuku):
  adb shell pm grant com.lite.launcher android.permission.WRITE_SECURE_SETTINGS
Music card: if Android says "setting unavailable" for notification access, go to Settings > Apps > Lite Home > (three dots) > Allow restricted settings.
