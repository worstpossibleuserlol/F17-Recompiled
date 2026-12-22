# F17 UI and feature notes

## UI changes
- Scrollable vertical home dashboard with FIFA 17 title artwork, a bundled pitch banner, launch status and quick actions.
- The All Menus directory remains scrollable. About is the final menu entry.
- Charcoal/graphite surfaces replace pure black; FIFA yellow is the primary accent and pitch green is an optional surface.
- Tabler outline vector icons, rounded cards, yellow accents, ripple feedback and smooth page transitions.
- UI density, button shape, accent colour, animation and haptic feedback can be customized.

## Added runtime-aware feature
Performance Profiles save presets for internal resolution, output scaler, FSR sharpness and CAS sharpness. These settings are read by RuntimeBridge when the game session starts. They do not overclock the phone or guarantee a frame-rate result.

## Capability matrix
| Feature | Current state |
|---|---|
| Xenia / Xeo ARM64 runtime | Native library is integrated into the APK build; FIFA 17 physical-device boot remains unverified |
| ISO validation | Read-only FIFA 17 title-ID and NTSC-U region gate |
| Internal resolution | Passed to Xenia through RuntimeBridge |
| FPS limit (30/60) | Passed to the Xenia configuration bundle; effective pacing requires gameplay testing |
| VSync | Passed to the Xenia configuration bundle; requires gameplay testing |
| Keep Screen Awake | Applied as an Android gameplay-window flag |
| FSR / CAS | Passed to the native Vulkan presenter; physical-device visual/performance validation remains required |
| Physical gamepads | Android device detection and Xenia HID integration already present |
| Touch controller | Xbox 360 overlay with saved custom layout |
| Mod library | Private import and selection work; runtime mounting is not implemented |
| Frame generation | Not available: no motion-vector / optical-flow interpolation pipeline |
| Save states | Not available in the current Android integration |
| Aspect-ratio override | Not mapped to the native RuntimeBridge |
| CPU worker / FPS overlay / shader-cache tuning | Not exposed as active controls; status/help pages explain limitations |

FSR/CAS are spatial scaling and sharpening filters, not frame generation and not the standalone Windows Lossless Scaling application. A high-refresh-rate display does not create synthetic frames.

## Open-source UI resources
Selected outline SVGs are adapted from Tabler Icons and converted to Android VectorDrawable XML so the interface works offline. The upstream paths and MIT license are recorded in THIRD_PARTY_NOTICES.md.

## Verification boundary
A passing CI build proves compilation, unit tests, lint and ARM64 APK packaging only. FIFA 17 boot, controller mapping, Vulkan rendering, sustained FPS, heat and stability require physical-device testing.
