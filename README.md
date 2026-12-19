# Flattery Smooth for Galaxy Watch

**Swipe up from the bottom of your watch face to open a honeycomb app grid. Swipe right from the left edge to go back.** Keep your current watch face and leave the hardware buttons free for other shortcuts.

[**Download the Wear OS preview APK**](https://github.com/bayshades/Apple-Watch-Style-Swipe-Up-Launcher-for-Galaxy-Watch/raw/refs/heads/main/downloads/Flattery-Smooth-0.0.13-preview.apk) · [SHA-256](downloads/SHA256SUMS) · [Setup](#setup) · [Report an issue](https://github.com/bayshades/Apple-Watch-Style-Swipe-Up-Launcher-for-Galaxy-Watch/issues)

![Gesture guide. Start on the small bar at the bottom center of the dial to open Flattery. Pull right from the far left of the grid to close it.](docs/gestures.svg)

An independent modification of [agronick's Flattery](https://github.com/agronick/Flattery), based on [0.0.13](https://github.com/agronick/Flattery/commit/f1b8e7709d8f506b8393b181e0a320472cf127df). The original project created the Apple Watch–style launcher for Wear OS. Smooth focuses on reaching that grid from a Samsung watch face and making it easier to navigate.

## What changes in daily use?

| Friction | What Smooth changes |
| --- | --- |
| Finding the launcher or giving up a button shortcut | An optional accessibility service adds a small handle at the bottom of the watch face. Start there to open the grid directly. |
| Samsung's drawer flashing before the grid appears | The handle catches the upward gesture before the Samsung drawer receives it. Starting above the handle can still trigger a brief flash. |
| The grid appearing abruptly | The grid slides up over the dial and slows as it settles. The animation follows the system animator scale, about 220 ms at 0.5×. |
| Leaving the grid without pressing a button | Drag from the far left and release after crossing a quarter of the display. A shorter pull snaps back. Drags from the middle still pan the grid. |
| The grid lagging behind a finger | The original drawing code skipped refresh requests less than 33 ms apart. Smooth lets Android schedule redraws with the display and prepares the grid once per draw. |
| Extra work when icons reach the round bezel | Smooth renders app icons into bitmaps when it loads the grid, simplifies edge calculations and skips sorting when there is no custom drawing order. |
| Moving icons near the screen edge | Reordering runs on the UI thread and stops its scrolling callback when the view detaches. |

### What we tested

On a **Galaxy Watch7 (SM-L310), Wear OS 6**, with a Facer watch face, three bottom-handle swipes at different speeds all took the direct path. Two left-edge swipes returned to the dial. A short pull and a drag from the middle both kept the grid open. The quick settings panel hid the handle.

An opening animation showed consecutive frames about 16.6 ms apart on that watch. This is a short observation. Sustained frame rate and battery life have not been benchmarked. The English service description and feedback link were updated for this preview after the gesture tests.

## Setup

1. Download the [preview APK](https://github.com/bayshades/Apple-Watch-Style-Swipe-Up-Launcher-for-Galaxy-Watch/raw/refs/heads/main/downloads/Flattery-Smooth-0.0.13-preview.apk) and check its [SHA-256 digest](downloads/SHA256SUMS). This is a locally test-signed preview. Install it **on the watch**.
2. With ADB already paired and connected to your watch, run the following from the download directory. Replace `WATCH_SERIAL` with the watch entry shown by `adb devices`.

   ```sh
   adb devices
   adb -s WATCH_SERIAL install -r Flattery-Smooth-0.0.13-preview.apk
   ```

3. Open **Flattery Smooth** once from the watch's apps. You can use the grid on its own.
4. To enable the bottom gesture, open **Settings → Accessibility** on the watch. Look under installed apps or services for **Flattery Smooth • Swipe up**. Review the permission prompt and enable it only if you are comfortable with the access described below. Menu names vary.
5. Return to the unlocked, awake watch face. Put your finger on the small bottom-center bar and slide up. You can turn wireless debugging off after setup.

Smooth uses `com.agronick.launcher.smooth`, so the original Flattery can stay installed. An update to Smooth needs a matching signing certificate. If you built your own copy, check the signature before replacing it. Uninstalling a copy can erase its saved layout.

## How the gesture works

The service listens for accessibility events from Samsung's watch UI (`com.samsung.android.wearable.sysui`). It checks the focused window, view IDs and bounds to distinguish the watch face from the app drawer. The bottom handle is an accessibility overlay. Samsung's system launcher remains in place.

- **Direct path** — The touch area spans the middle 60% of the screen width and the bottom 14% of its height. It captures touches there, so a complication under the handle can be harder to tap.
- **Fallback** — If Samsung opens its full app drawer first, the service checks for both drawer views, sends Back and opens Smooth. The stock grid can appear briefly during this handoff.
- **Back gesture** — Start in the leftmost 14% of the grid and drag mostly horizontally. To move icons across the screen, start farther in.

The service depends on Samsung UI identifiers. Updates can change them. Other watches, firmware versions and watch faces are unverified. If the bar is missing, return to the main dial, wake and unlock the watch, then check that the service is enabled. You can still launch the app manually.

## Permissions and privacy

Android gives accessibility services powerful access. Review [DrawerService.kt](app/src/main/java/com/agronick/launcher/DrawerService.kt) and its [event filter](app/src/main/res/xml/drawer_service.xml) before enabling the gesture. The service checks window focus while the handle is visible. It does not save screen contents or transmit accessibility events. The launcher queries installed apps to build its grid and stores layout preferences locally. The feedback button opens this project's GitHub issues on your paired phone.

**Restore Samsung's gesture** by disabling **Flattery Smooth • Swipe up** in Accessibility. To remove Smooth completely, run `adb -s WATCH_SERIAL uninstall com.agronick.launcher.smooth`. Neither step requires changing your default launcher.

## Build from source

Use JDK 21, Android SDK Platform 34 and Build Tools 34.0.0. Set `ANDROID_HOME` or configure the SDK in Android Studio. The included wrapper uses Gradle 8.5.

```sh
git clone https://github.com/bayshades/Apple-Watch-Style-Swipe-Up-Launcher-for-Galaxy-Watch.git
cd Apple-Watch-Style-Swipe-Up-Launcher-for-Galaxy-Watch
./gradlew :app:assembleDebug
```

On Windows, use `gradlew.bat :app:assembleDebug`. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Your local debug key will differ from the preview key. The preview signing key is private.

## Credits and feedback

Original launcher by [agronick and the Flattery contributors](https://github.com/agronick/Flattery/graphs/contributors). Gesture integration and rendering changes maintained here by [bayshades](https://github.com/bayshades). This community project is independent of Samsung, Google and Apple.

For [bug reports](https://github.com/bayshades/Apple-Watch-Style-Swipe-Up-Launcher-for-Galaxy-Watch/issues), include your watch model, Wear OS and One UI versions, whether the bar was visible and where the swipe started. Keep pairing codes, serial numbers and private notifications out of reports.
