# F17 Recompiled

**F17 Recompiled 1.0.3-alpha** is an Android ARM64 application integrating the Xeo Android port of Xenia Canary as its Xbox 360 execution backend. It is a runtime-based Xbox 360 emulation project, not an EA source-code recompile or a remake.

## Interface and navigation
- Matte-black and graphite surfaces, white typography and a restrained F17-yellow accent.
- Landscape-first home screen with a dedicated, scrollable menu directory.
- Game Library, Launch & Compatibility, Controller & Input, Display & Graphics, Scaling, Performance, Audio, Drivers, Storage, Mods, Save Data, Shader Cache, Diagnostics, Updates, Accessibility, Help and About.
- About remains at the bottom of the menu.

## Updated dashboard and menu system

The home screen is now a scrollable FIFA-style dashboard with a pitch banner, FIFA 17 artwork, quick launch/import/library actions and a shortcut to the full menu directory. The **About** page remains the final item in the scrollable All Menus list.

The UI uses graphite and pitch-green surfaces with FIFA-yellow accents, Tabler outline icons, rounded cards, ripple feedback, smooth scrolling, page transitions and optional haptics. Theme, density, accent, motion and button shape remain customizable.

Performance Profiles apply presets only to the settings passed through RuntimeBridge: internal resolution, output scaler and FSR/CAS sharpness. FPS limit, VSync and Keep Screen Awake remain available because the current runtime integration maps them. Aspect-ratio overrides are not exposed because they are not mapped.

See [docs/UI_AND_FEATURES.md](docs/UI_AND_FEATURES.md) for the runtime capability matrix. Frame generation and save states are unavailable; imported mods can be selected but are not mounted by Xenia.

## Game import and launch
- Android document picker with persistent read permission; `.iso` and `.xiso` images are accepted, opened read-only and not copied.
- Manual re-verification from Storage, with file-size and last-verification details surfaced in diagnostics.
- Launch gate checks the Xbox 360 XDVDFS/XEX metadata for FIFA 17 title ID `0x454109F4` without restricting the XEX region mask (NTSC-U, PAL/Europe, NTSC-J and region-free images).
- Launch also checks for ARM64, Vulkan 1.0 and the packaged native runtime.
- The metadata check does not prove that a dump is complete or authentic.

## Runtime-connected settings
- Internal display resolution is passed to Xenia.
- FPS cap (30/60) and VSync are passed to Xenia's configuration bundle.
- FSR/CAS output filters use Xenia's Vulkan presenter.
- Keep-screen-awake is applied to the gameplay Activity.
- The on-screen Xbox 360 controller supports touch input and saved movable layout; external gamepads are listed when Android reports them.

## Explicit alpha limitations
- FIFA 17 has **not** been verified booting or running on a physical Android device.
- Frame generation is unavailable; the runtime currently exposes spatial scaling/sharpening only.
- "Lossless-style scaling" refers to Xenia's built-in FidelityFX FSR/CAS filters, not the separate desktop Lossless Scaling application.
- Imported mods are stored privately but are not mounted or loaded by Xenia.
- Save-state controls, F17-managed save backups, audio tuning, live performance overlay, shader-cache management and driver replacement are not implemented.
- JSON driver profiles may be stored for reference but are not applied to Android's Vulkan driver.
- A passing CI build establishes compilation/package checks, not gameplay compatibility.

## Build
The CI workflow pins Xeo/Xenia source revisions, initializes the required runtime dependencies, builds the ARM64 native runtime, runs unit tests and Android lint, and verifies that `lib/arm64-v8a/libxeo.so` is packaged.

See [docs/RUNTIME.md](docs/RUNTIME.md) and [docs/ROADMAP.md](docs/ROADMAP.md).

## Licensing and trademarks
Xeo and Xenia Canary are third-party projects; retain their BSD 3-Clause licenses and notices. F17 Recompiled is not affiliated with or endorsed by EA, Microsoft or Xbox. Use game images and mods you are legally entitled to use.
