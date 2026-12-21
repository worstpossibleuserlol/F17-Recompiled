# F17 Recompiled

**F17 Recompiled** is an Android ARM64 app integrating the Xeo Android port of Xenia Canary as its Xbox 360 execution backend. It keeps a minimal black-and-yellow, landscape-only interface, ISO import flow, settings, customization, controller overlay and a private mod library.

> **Status:** Native runtime integration is wired into the Android project and the debug APK build compiles Xeo's CMake target. The latest native build has not yet been confirmed. FIFA 17 compatibility is unverified.

## Main menu
- **Launch** — enabled only when the native runtime is packaged, Vulkan 1.0 is available, and the imported image's `default.xex` metadata identifies FIFA 17 Xbox 360 (title ID `0x454109F4`) in NTSC-U.
- **Import ISO** — Android document picker with persistent read access. The ISO is not copied or modified.
- **Customize** — theme, accent colour, density, button style and restrained transitions.
- **Settings** — graphics, drivers, performance, controller, audio, storage, mods and diagnostics.
- **About** — project information and repository link.

## Runtime
Xeo is pinned as a submodule at `runtime/xeo`; its Xenia Canary source is pinned as a nested submodule. F17 builds the upstream CMake project into `libxeo.so` and hosts the native window bridge inside F17's Android app. See [docs/RUNTIME.md](docs/RUNTIME.md).

## Mods
Users can import multiple Xbox 360 mod files into F17 private storage, select/deselect them and delete the app's copies. Actual mod mounting is not implemented yet. Importing a file does not mean Xenia applies it; F17 does not patch the source ISO.

## Build
Requirements: JDK 17, Gradle 8.9, Android SDK 35, NDK 26.1.10909125, CMake 3.22.1, `glslang-tools` and `spirv-tools`.

```bash
git submodule update --init --recursive
bash runtime/xeo/setup.sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```
APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## License and trademarks
Xeo and Xenia Canary use BSD 3-Clause. Retain upstream licenses and notices when redistributing. F17 Recompiled is independent and not affiliated with or endorsed by EA, Microsoft or Xbox. Use game images and mods you are legally entitled to use.
