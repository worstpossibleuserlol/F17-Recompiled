# F17 Recompiled runtime integration

## Pinned engine
- Xeo: https://github.com/chuckstation/xeo
- Xeo commit: `e583bbcde2ceb161701cdf1bdda70f99d4243832` (August 13, 2026)
- Xeo's nested Xenia gitlink: `95a5c3ee250f80c3b9d139658649d9ffb6db3eec` (does not contain an ARM64 PPC JIT).
- ARM64-capable Xenia Canary pin: `67cdaad18d464e744496835d064ff528f34e8b81` (March 2026, `arm64` branch).
- License: BSD 3-Clause. Retain `runtime/xeo/LICENSE` and `runtime/xeo/NOTICE.md`.
- Xeo's repository is an archived research baseline; review all upstream patch/API compatibility before release.

## Android/Bionic compatibility
The pinned Xenia Canary revision is checked out by `scripts/pin_xenia_canary.sh` so CI does not silently build against a moving branch head. This revision uses the `console.h` / `console_posix.cc` interface; it no longer contains the old `ConsoleWindow` class, so F17 does not compile a synthetic console-window stub.

Before CMake runs, `scripts/patch_xenia_android.py` verifies and applies narrow compatibility changes:
- Guards optional game-patcher and desktop settings-dialog source lists when those source files are absent from the pinned upstream revision.
- Adds Xenia's ARM64 A64 CPU backend sources to the Android target.
- Wires `A64Backend` into emulator initialization when the upstream pin does not already contain it.
- Registers `AndroidInputDriver` with Xenia's HID factory. This is essential: otherwise the JNI touch-gamepad callback would update a static input state that the emulator never reads, and Xenia would fall back to its no-op controller.
- Keeps the Android console and logging path supplied by the pinned upstream implementation.

Xeo initializes nested dependencies with serialized shallow fetches to avoid Git's concurrent shallow-metadata race.
 
## Integration design
F17 compiles the upstream CMake project into `libxeo.so` inside its own APK. The Xeo launcher, settings UI and app identity are not imported. F17 supplies the minimum JNI lifecycle/surface adapters using the exact `org.adars.xeo.emulator` class names expected by Xeo's exported native symbols.

F17 opens the selected document read-only and keeps a `ParcelFileDescriptor` alive during the game session. It passes `/proc/self/fd/N` as Xenia's `target` cvar, avoiding a second copy of a multi-gigabyte ISO. Xeo's touch-controller overlay and JNI gamepad-state callback are used inside the game activity.

## FIFA 17 USA gate
The read-only inspector checks common raw XISO/XGD1/XGD2/XGD3 partition offsets, validates the XDVDFS volume descriptor, traverses the directory tree to `default.xex`, and reads:
- the XEX2 security block's region field at offset `0x178` relative to that block; and
- the XEX optional execution-info header (`0x00040006`) to read the title ID.

Launch is permitted only for FIFA 17 Xbox 360 title ID `0x454109F4` and NTSC-U region `0x000000FF`. Other titles/regions are rejected; missing or malformed metadata stays unknown and cannot launch. This checks declared metadata, not cryptographic authenticity or completeness of the dump.

## 1.0.0-alpha integration limits
- The source and JNI boundary are integrated. The build now targets the ARM64 A64 PPC JIT and includes the Android HID driver; CI must still complete a native build, tests, lint and ARM64 package verification before an APK artifact is considered ready.
- A successful native compile does not prove FIFA 17 boots. FIFA 17 USA has not been tested on a physical device.
- Internal resolution is passed as `internal_display_resolution`; VSync is passed as the `vsync` boolean; the 30/60 FPS selection is passed as `framerate_limit`. These are configuration-wired but still require physical-device/gameplay testing to confirm effective frame pacing. The aspect-ratio preference is still UI-only.
- The Keep Screen Awake option is applied as an Android window flag. Audio, live FPS overlay, CPU worker tuning, shader-cache controls, native driver replacement, save-state management and F17 save backups are not implemented.
- Imported mods are kept in private app storage with selected-state management. Xenia mod mounting/load order is not connected yet.
- Physical-device testing remains required for ISO access, GPU initialization, gameplay, controls, exit, save behaviour and crash recovery.

## Session exit and resume
The launcher retains the selected ISO URI and persistable read permission separately from `last_session_started`. If Resume last game is selected and a previous session started successfully, opening the app verifies the saved image and starts the game. The gameplay activity exposes an always-visible F17 MENU button and Android Back menu. RETURN TO F17 MENU clears only `last_session_started` and finishes the game activity; the existing MainActivity is revealed with the ISO and permissions preserved. EXIT F17 APP clears the resume marker and closes the task. Crashes and failed native initialization also clear the marker.

## Driver package manager
F17 can import ZIP/APK bundles containing native libraries or a raw little-endian ARM64 ELF `.so`, validate package structure, store the original package privately and let the user set a display alias. Turnip is shown as an Adreno-only profile. The active renderer remains Android's System Vulkan driver in this alpha: the app does not replace vendor HAL files, install system drivers, or dynamically load arbitrary driver libraries. Preferred profile selection is metadata only pending a reviewed native loader and per-device validation.

## Build
JDK 17, Gradle 8.9, Android SDK 35, NDK 26.1.10909125, CMake 3.22.1, glslang-tools and spirv-tools.

```sh
git submodule update --init --depth 1 runtime/xeo
git -C runtime/xeo submodule update --init --depth 1 xenia-upstream
bash scripts/pin_xenia_canary.sh
python3 scripts/patch_xeo_setup.py
bash runtime/xeo/setup.sh
python3 scripts/patch_xenia_android.py
cd runtime/xeo
export VULKAN_SDK=/usr
if [[ -f xenia-upstream/xenia-build.py ]]; then XENIA_BUILD_TOOL=xenia-build.py; else XENIA_BUILD_TOOL=xenia-build; fi
python3 "xenia-upstream/$XENIA_BUILD_TOOL" buildshaders --target spirv
cd ../..
./gradlew :app:assembleDebug
```
