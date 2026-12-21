# F17 Recompiled runtime integration

## Pinned engine
- Xeo: https://github.com/chuckstation/xeo
- Xeo commit: `e583bbcde2ceb161701cdf1bdda70f99d4243832`
- Nested Xenia Canary commit: `8e45fedec3bcd03c80544721d2be8cff2bb86d6c`
- License: BSD 3-Clause. Retain `runtime/xeo/LICENSE` and `runtime/xeo/NOTICE.md`.
- Xeo's repository is archived; treat it as a pinned research baseline requiring review before release.

## Android/Bionic compatibility
The pinned Xenia Canary revision is checked out by `scripts/pin_xenia_canary.sh` so CI does not silently build against a moving branch head. Before CMake runs, `scripts/patch_xenia_android.py` excludes the desktop POSIX terminal-window source (`console_window_posix.cc`) and adds F17's Android no-op console factory. The POSIX source calls `secure_getenv` and `posix_spawnp`, which are not part of Android's Bionic app environment; a desktop terminal window is not meaningful inside the Android UI. Runtime logging remains available through Android logcat.

The patch script verifies its expected upstream CMake anchors, refuses to overwrite an unexpected source file, and is safe to run repeatedly. Xeo initializes its nested dependencies with serialized shallow fetches to avoid Git's concurrent shallow-metadata race without downloading full repository history. It also replaces the Android-invalid integer `reinterpret_cast` of `pthread_self()` in Xenia's Linux mutex implementation with an integer `static_cast`; on Android/Bionic, `pthread_t` is an integer type, and the compiler rejects the former cast. If the pinned upstream project changes those anchors, CI stops rather than applying a fuzzy edit.

## Integration design
F17 compiles the upstream CMake project into `libxeo.so` inside its own APK. The Xeo launcher, settings UI and app identity are not imported. F17 supplies the minimum JNI lifecycle/surface adapters using the exact `org.adars.xeo.emulator` class names expected by Xeo's exported native symbols.

F17 opens the selected document read-only and keeps a `ParcelFileDescriptor` alive during the game session. It passes `/proc/self/fd/N` as Xenia's `target` cvar, avoiding a second copy of a multi-gigabyte ISO. Xeo's touch-controller overlay and JNI gamepad-state callback are used inside the game activity.

## FIFA 17 USA gate
The read-only inspector checks common raw XISO/XGD1/XGD2/XGD3 partition offsets, validates the XDVDFS volume descriptor, traverses the directory tree to `default.xex`, and reads:
- the XEX2 security block's region field at offset `0x178` relative to that block; and
- the XEX optional execution-info header (`0x00040006`) to read the title ID.

Launch is permitted only for FIFA 17 Xbox 360 title ID `0x454109F4` and NTSC-U region `0x000000FF`. Other titles/regions are rejected; missing or malformed metadata stays unknown and cannot launch. This checks declared metadata, not cryptographic authenticity or completeness of the dump.

## Current integration limits
- The source and JNI boundary are integrated; CI must still complete a native build and package `libxeo.so`.
- A successful native compile does not prove FIFA 17 boots. FIFA 17 USA has not been tested on a physical device.
- FPS, VSync, resolution and other saved preferences are not yet mapped to confirmed Xenia cvars. They remain saved UI preferences rather than runtime-effective toggles.
- Imported mods are kept in private app storage with selected-state management. Xenia mod mounting/load order is not connected yet.
- Physical-device testing remains required for ISO access, GPU initialization, gameplay, controls, exit, save behaviour and crash recovery.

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
python3 xenia-upstream/xenia-build.py buildshaders --target spirv
cd ../..
./gradlew :app:assembleDebug
```
