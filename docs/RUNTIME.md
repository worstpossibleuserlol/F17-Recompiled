# Runtime foundation

## Pinned candidate: Xeo

F17 tracks Xeo as an unmodified Git submodule at:

- Repository: https://github.com/chuckstation/xeo
- Pinned commit: e583bbcde2ceb161701cdf1bdda70f99d4243832
- Upstream license: BSD 3-Clause (see runtime/xeo/LICENSE and runtime/xeo/NOTICE.md)
- State at the time of inspection: the GitHub repository is archived.

Xeo describes itself as an Android port of Xenia Canary. Its README lists Android 7+, Vulkan 1.0, ARM64 or x86_64 and legal game dumps in ISO, XEX, STFS or ZAR formats. Its documented native build toolchain includes JDK 17, Android NDK 26.1.10909125, CMake 3.22.1 and Gradle 8.9.

## Important integration boundary

The submodule is source research and a pinned dependency candidate; it is not yet connected to F17's app module. Xeo currently uses its own Android application ID, Java package, activities, JNI bridge, native CMake project and Xenia patch layer. It cannot simply be copied into F17 and assumed to work.

F17's RuntimeBridge remains deliberately disabled until we:
1. Reconcile the upstream native build and Android manifest with F17's application.
2. Port the minimum engine/JNI surface without importing Xeo's unrelated UI.
3. Retain upstream notices and required third-party licenses.
4. Implement real ISO/container parsing and verify the USA region from game metadata.
5. Pass F17 graphics, input, audio and selected-mod configuration into the runtime.
6. Confirm that the engine can launch and run FIFA 17 on an ARM64 Android device.

No compatibility or performance claim is made for FIFA 17 yet. A file extension alone is not proof of region or a valid game dump.

## Initializing the submodule

```sh
git submodule update --init --recursive runtime/xeo
```

The upstream Xeo repository is archived, so treat it as a pinned baseline that needs a maintenance and security review before release.
