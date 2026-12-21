# F17 Recompiled

**F17 Recompiled** is an Android ARM64 application integrating the Xeo Android port of Xenia Canary as its Xbox 360 execution backend. It keeps its own minimal black-and-yellow, landscape-only interface, ISO import flow, settings, customization, touch/gamepad controls and private mod library.

> **Status:** Native runtime integration is wired into the Android project and the debug APK build now compiles Xeo's CMake target. The latest native build has not yet been confirmed. FIFA 17 compatibility is unverified.

## Main menu
- **Launch** — enabled only when the Xenia library is packaged, Vulkan 1.0 is available, and the imported image's `default.xex` security metadata is NTSC-U.
- **Import ISO** — Android document picker with persistent read access. The ISO is not copied or modified.
- **Customize** — black/charcoal themes, accent colour, density, button style and restrained transitions.
- **Settings** — graphics, drivers, performance, controller, audio, storage, mods and diagnostics.
- **About** — project information and repository link.

## Runtime
Xeo is pinned as a submodule at `runtime/xeo`; its Xenia Canary source is pinned as a nested submodule. F17 builds the upstream CMake project into `libxeo.so` and hosts the native window bridge inside F17's own Android application. See [docs/RUNTIME.md](docs/RUNTIME.md).

## ISO checks
F17 performs a read-only XDVDFS scan of common Xbox 360 partition layouts, locates `default.xex`, and reads the XEX2 security-block region field. Only NTSC-U (`0x000000FF`) is accepted as USA. Unknown and malformed files remain unlaunchable. This lightweight parser is not a cryptographic authenticity check.

## Mods
Users can import multiple personal Xbox 360 mod files into F17 private storage, select/deselect them and delete the app's copies. Actual mod mounting is **not yet implemented**. Importing a file does not mean Xenia applies it; F17 does not patch the source ISO.

## Build
Requirements: JDK 17, Gradle 8.9, Android SDK Platform 35, NDK 26.1.10909125, CMake 3.22.1, `glslang-tools` and `spirv-tools`.

```bash
git submodule update --init --recursive
bash runtime/xeo/setup.sh
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions runs the native build, unit tests and lint on the runtime-foundation branch.

## License and trademarks
Xeo and Xenia Canary use BSD 3-Clause. Keep upstream license and notices when redistributing: `runtime/xeo/LICENSE` and `runtime/xeo/NOTICE.md`. F17 Recompiled is not affiliated with or endorsed by EA, Microsoft or Xbox. Use game images and mods you are legally entitled to use.
