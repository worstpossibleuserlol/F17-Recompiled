# F17 Recompiled

Android ARM64 project for a landscape-only FIFA 17 Xbox 360 (USA) experience.

The development work is currently organized on feature branches:

- [Android app shell](https://github.com/worstpossibleuserlol/F17-Recompiled/tree/feature/android-app-shell) — native Android UI, app icon, ISO document import, settings, customization, controller/audio preferences, private mod library and CI.
- [Runtime foundation](https://github.com/worstpossibleuserlol/F17-Recompiled/tree/feature/runtime-foundation) — pinned Xeo/Xenia Android runtime research and integration notes.

## Current status

The Android front end is being built and checked by GitHub Actions. The Xbox 360 runtime is not yet integrated into F17. The app deliberately does not claim that FIFA 17 is playable: ISO region verification, the native launch bridge, and game compatibility testing remain release blockers.

Importing user-owned mods is implemented as private file storage and selection. Actual application/mounting of mod files still requires runtime support.

## Build status

See [GitHub Actions](https://github.com/worstpossibleuserlol/F17-Recompiled/actions) for current Android build, unit-test and lint results. Successful workflow runs upload a debug APK artifact for the front end.

## Repository

https://github.com/worstpossibleuserlol/F17-Recompiled

## Disclaimer

F17 Recompiled is an independent project and is not affiliated with or endorsed by Electronic Arts, Microsoft or Xbox. FIFA and Xbox are trademarks of their respective owners. Use legally obtained game files and mods you have permission to use.
