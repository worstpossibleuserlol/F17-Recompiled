# F17 Recompiled roadmap

Release target: **1.0.1-alpha**.

## Implemented and build-checked
- Pinned Xeo/Xenia ARM64 runtime integration and native APK packaging.
- FIFA 17 USA ISO metadata inspection and launch gating.
- Persistent, read-only Android document access for the selected ISO.
- Touch Xbox 360 controller overlay with move/save/reset layout.
- Xenia Vulkan output scaling/sharpening (FSR/CAS) and internal resolution wiring.
- FPS-cap and VSync configuration wiring; Keep Screen Awake behavior.
- Black/yellow interface, navigable menu directory, game library and launch preflight.
- Android gamepad detection and copyable diagnostics report.

## Implemented launcher and driver management (with clear capability boundary)
- In-game always-visible F17 MENU control plus Android Back actions for Resume, Return to F17 Menu and Exit F17 App.
- Returning to the launcher clears only the resume marker and preserves ISO URI permission, user settings and controller layout.
- Session page for Open menu / Resume last game behaviour; home changes Import ISO to Change ISO when one is already retained.
- Private driver package library, safe archive / ARM64 ELF validation, editable display aliases, preferred profile metadata and Adreno-only Turnip eligibility messaging. Android System Vulkan remains the actual active driver.

## Planned, requires native/runtime implementation
- Real save-state creation, restore and save-management UI.
- Xenia mod mounting and load-order support.
- Audio latency/output controls.
- Native driver profile application and driver compatibility checks.
- Live FPS/frame-time overlay and configurable CPU worker controls.
- Shader-cache inspection, export and safe clear operations.
- In-app update checking / signed update installation.
- Multi-game library, per-game profiles and per-game controller presets.

## Unavailable / not promised
- Frame generation: no supported motion-vector or optical-flow interpolation backend is connected.
- Desktop Lossless Scaling application: not integrated; only Xenia's built-in FSR/CAS filters are available.
- FIFA 17 gameplay compatibility: not verified on physical hardware. A successful CI build does not establish that the game boots or runs.
