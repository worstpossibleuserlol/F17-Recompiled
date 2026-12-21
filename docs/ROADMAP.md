# F17 Recompiled roadmap

## Android front end
- [x] Landscape-only Android activity
- [x] User-provided FIFA 17 artwork as app icon
- [x] Launch, Import ISO, Customize, Settings and About menus
- [x] Android document picker and persistent ISO permission
- [x] Explicit USA-region requirement
- [x] Saved 30/60 FPS, scaling, filtering, VSync and aspect preferences
- [x] Driver profile settings and JSON profile import
- [x] Performance, controller, audio, storage and diagnostics pages
- [x] Private multi-file mod import, selection and deletion
- [x] About page with repository link
- [x] CI build, unit test and lint workflow

## Runtime integration
- [ ] Integrate the pinned Xbox 360 engine and native build
- [ ] Implement actual ISO format and USA-region inspection
- [ ] Connect Java/JNI launch path and game lifecycle
- [ ] Mount supported Xbox 360 mod formats without modifying source ISO
- [ ] Pass graphics, CPU, audio and controller settings to engine
- [ ] Verify save state, session exit and auto-resume
- [ ] Test FIFA 17 USA on physical ARM64 Android device

## Release gate
Do not call the app playable until a connected engine verifies the USA image and an actual FIFA 17 session is tested.
