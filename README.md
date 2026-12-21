# F17 Recompiled

**F17 Recompiled** is an Android ARM64 project for a landscape-only FIFA 17 Xbox 360 (USA) experience. The app has a clean black interface with FIFA-yellow accents, persistent ISO selection, graphics and FPS preferences, controller configuration, customization, diagnostics and a private user-mod library.

**Status:** Android front end and import/settings foundation. The Xbox 360 runtime adapter is intentionally disabled until the engine is integrated and verified. Importing an ISO does not yet prove its region or make FIFA 17 playable.

## Main menu
- **Launch** — attempts execution only after a runtime is connected and the image is verified as USA.
- **Import ISO** — choose a user-owned Xbox 360 ISO through Android's document picker. Persistent read access is retained when supported.
- **Customize** — theme, accent, layout density, button shape, restrained transitions, UI sounds, FPS overlay preference and startup behaviour.
- **Settings** — display/graphics, drivers, performance, controls, audio, storage, mods and diagnostics.
- **About** — project information and this repository link.

## Mods
Import multiple files into the private F17 app directory. F17 does not execute, extract, patch or overwrite imported files. Users can select and delete imported copies. Actual mod mounting is pending runtime-specific support and a documented supported-format list.

## File safety
- No broad storage permission is requested; Android's Storage Access Framework is used.
- The ISO remains in its original location; F17 stores its URI and display name.
- If a document grant is lost, the saved reference is cleared and the app remains on the menu.
- Driver imports accept validated JSON profiles only. F17 does not install native driver binaries.
- Settings are preferences until a connected runtime consumes them.

## Build
Requirements: JDK 17, Android SDK Platform 35, Android Build Tools 35.0.0 and Gradle 8.9.
Run the Gradle wrapper task assembleDebug, testDebugUnitTest and lintDebug.
APK output: app/build/outputs/apk/debug/app-debug.apk.

## Repository
https://github.com/worstpossibleuserlol/F17-Recompiled

See the runtime-foundation branch for the pinned upstream runtime research.

## Disclaimer
F17 Recompiled is independent and is not affiliated with or endorsed by EA, Microsoft or Xbox. FIFA and Xbox are trademarks of their respective owners. Use legally obtained game files and mods you have permission to use.
