# F17 Recompiled runtime integration

## Pinned engine
- Xeo: https://github.com/chuckstation/xeo
- Xeo commit: `e583bbcde2ceb161701cdf1bdda70f99d4243832` (August 13, 2026)
- Xeo's nested Xenia gitlink: `95a5c3ee250f80c3b9d139658649d9ffb6db3eec` (does not contain an ARM64 PPC JIT).
- ARM64-capable Xenia Canary pin: `67cdaad18d464e744496835d064ff528f34e8b81` (March 2026, `arm64` branch).
- License: BSD 3-Clause. Retain `runtime/xeo/LICENSE` and `runtime/xeo/NOTICE.md`.
- Xeo's repository is an archived research baseline; review all upstream patch/API compatibility before release.

## Android/Bionic compatibility
The pinned Xenia Canary revision is checked out by `scripts/pin_xenia_canary.sh` so CI does not silently build against a moving branch head. Before CMake runs, `scripts/patch_xenia_android.py` excludes the desktop POSIX terminal-window source (`console_window_posix.cc`) and adds F17's Android no-op console factory. The POSIX source calls `secure_getenv` and `posix_spawnp`, which are not part of Android's Bionic app environment; a desktop terminal window is not meaningful inside the Android UI. Runtime logging remains available through Android logcat.

The patch script verifies its expected source/CMake anchors and refuses fuzzy edits. It excludes Xenia's desktop POSIX terminal-window implementation, adds F17's Android console factory, guards optional desktop patcher/settings sources, includes the ARM64 A64 CPU backend sources, and wires `A64Backend` into emulator initialization. It also registers the Android HID driver that receives the touch overlay's JNI button/stick/trigger state; without that registration Xenia would fall back to its no-op driver. Xeo initializes nested dependencies with serialized shallow fetches to avoid Git's concurrent shallow-metadata race.

## Integration design
F17 compiles the upstream CMake project into `libxeo.so` inside its own APK. The Xeo launcher, settings UI and app identity are not imported. F17 supplies the minimum JNI lifecycle/surface adapters using the exact `org.adars.xeo.emulator` class names expected by Xeo's exported native symbols.

F17 opens the selected document read-only and keeps a `ParcelFileDescriptor` alive during the game session. It passes `/proc/self/fd/N` as Xenia's `target` cvar, avoiding a second copy of a multi-gigabyte ISO. Xeo's touch-controller overlay and JNI gamepad-state callback are used inside the game activity.

## FIFA 17 USA gate
The read-only inspector checks common raw XISO/XGD1/XGD2/XGD3 partition offsets, validates the XDVDFS volume descriptor, traverses the directory tree to `default.xex`, and reads:
- the XEX2 security block's region field at offset `0x178` relative to that block; and
- the XEX optional execution-info header (`0x00040006`) to read the title ID.

Launch is permitted only for FIFA 17 Xbox 360 title ID `0x454109F4` and NTSC-U region `0x000000FF`. Other titles/regions are rejected; missing or malformed metadata stays unknown and cannot launch. This checks declared metadata, not cryptographic authenticity or completeness of the dump.

## Current integration limits
- The source and JNI boundary are integrated. The build now targets the ARM64 A64 PPC JIT and includes the Android HID driver; CI must still complete a native build, tests, lint and ARM64 package verification before an APK artifact is considered ready.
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
if [[ -f xenia-upstream/xenia-build.py ]]; then XENIA_BUILD_TOOL=xenia-build.py; else XENIA_BUILD_TOOL=xenia-build; fi
python3 "xenia-upstream/$XENIA_BUILD_TOOL" buildshaders --target spirv
cd ../..
./gradlew :app:assembleDebug
```
