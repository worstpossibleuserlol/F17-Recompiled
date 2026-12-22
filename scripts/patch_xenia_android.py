#!/usr/bin/env python3
"""Apply small, reproducible Android/Bionic adaptations to the pinned Xeo tree.

This deliberately removes Xenia's desktop POSIX terminal-window implementation
from the Android target. That implementation calls glibc/Linux desktop APIs
(secure_getenv and posix_spawnp) that are unavailable in Android's Bionic libc.
Android logging remains available through Xeo's Android logging backend.
"""
from __future__ import annotations

import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
XEO = ROOT / "runtime" / "xeo"
CMAKE = XEO / "app" / "src" / "main" / "cpp" / "CMakeLists.txt"
XENIA = XEO / "xenia-upstream"
BASE = XENIA / "src" / "xenia" / "base"
PATCH_SOURCE = ROOT / "patches" / "xenia" / "base" / "console_window_android.cc"
TARGET_SOURCE = BASE / "console_window_android.cc"
# Xeo's pinned Xenia revision already uses a portable pthread_t conversion.
# Do not patch mutex.cc: this revision has no such implementation there.

OLD_FILTER = 'list(FILTER XE_BASE_SRCS EXCLUDE REGEX "test|_demo|debugging_mac|console_app_main")'
NEW_FILTER = 'list(FILTER XE_BASE_SRCS EXCLUDE REGEX "test|_demo|debugging_mac|console_app_main|console_window_posix")'
PLATFORM_ANCHOR = "set(XE_BASE_PLATFORM_SRCS\n"
PLATFORM_LINE = "  " + "$" + "{XE_SRC}/xenia/base/console_window_android.cc\n"

OLD_PATCHER_BLOCK = """set(XE_PATCHER_SRCS
  ${XE_SRC}/xenia/patcher/patch_db.cc
  ${XE_SRC}/xenia/patcher/patcher.cc
  ${XE_SRC}/xenia/patcher/plugin_loader.cc
)"""
NEW_PATCHER_BLOCK = """# The pinned upstream Xenia revision does not ship optional game-patcher sources.
# Enable them only when the complete source set is supplied by a compatible fork.
if(EXISTS "${XE_SRC}/xenia/patcher/patch_db.cc" AND
   EXISTS "${XE_SRC}/xenia/patcher/patcher.cc" AND
   EXISTS "${XE_SRC}/xenia/patcher/plugin_loader.cc")
  set(XE_PATCHER_SRCS
    ${XE_SRC}/xenia/patcher/patch_db.cc
    ${XE_SRC}/xenia/patcher/patcher.cc
    ${XE_SRC}/xenia/patcher/plugin_loader.cc
  )
else()
  set(XE_PATCHER_SRCS)
  message(STATUS "Optional Xenia game-patcher sources unavailable; disabling that component.")
endif()"""

APP_MAIN = XENIA / "src" / "xenia" / "app" / "xenia_main.cc"

OLD_APP_BLOCK = """set(XE_APP_SRCS
  ${XE_SRC}/xenia/app/xenia_main.cc
  ${XE_SRC}/xenia/app/emulator_window.cc
  ${XE_SRC}/xenia/app/discord/discord_presence.cc
  ${XE_SRC}/xenia/app/console_settings_dialog.cc
  ${XE_SRC}/xenia/app/profile_dialogs.cc
)"""
NEW_APP_BLOCK = """set(XE_APP_SRCS
  ${XE_SRC}/xenia/app/xenia_main.cc
  ${XE_SRC}/xenia/app/emulator_window.cc
  ${XE_SRC}/xenia/app/discord/discord_presence.cc
)
foreach(_optional_app_src
    "${XE_SRC}/xenia/app/console_settings_dialog.cc"
    "${XE_SRC}/xenia/app/profile_dialogs.cc")
  if(EXISTS "${_optional_app_src}")
    list(APPEND XE_APP_SRCS "${_optional_app_src}")
  else()
    message(STATUS "Optional Xenia app source unavailable: ${_optional_app_src}")
  endif()
endforeach()"""

OLD_HID_INCLUDE = """#include "xenia/hid/nop/nop_hid.h"
#if !XE_PLATFORM_ANDROID
#include "xenia/hid/sdl/sdl_hid.h"
#endif  // !XE_PLATFORM_ANDROID"""
NEW_HID_INCLUDE = """#include "xenia/hid/nop/nop_hid.h"
#if XE_PLATFORM_ANDROID
#include "xenia/hid/android_input_driver.h"
#endif  // XE_PLATFORM_ANDROID
#if !XE_PLATFORM_ANDROID
#include "xenia/hid/sdl/sdl_hid.h"
#endif  // !XE_PLATFORM_ANDROID"""

OLD_HID_OPTIONS = """#if XE_PLATFORM_WIN32
#define APU_OPTIONS "[any, nop, sdl, xaudio2]"
#define GPU_OPTIONS "[any, d3d12, vulkan, null]"
#define HID_OPTIONS "[any, nop, sdl, winkey, xinput]"
#elif XE_PLATFORM_LINUX
#define APU_OPTIONS "[any, alsa, nop, sdl]"
#define GPU_OPTIONS "[any, vulkan, null]"
#define HID_OPTIONS "[any, nop, sdl]"
#else
#define APU_OPTIONS "[any, nop, sdl]"
#define GPU_OPTIONS "[any, vulkan, null]"
#define HID_OPTIONS "[any, nop, sdl]"
#endif"""
NEW_HID_OPTIONS = """#if XE_PLATFORM_WIN32
#define APU_OPTIONS "[any, nop, sdl, xaudio2]"
#define GPU_OPTIONS "[any, d3d12, vulkan, null]"
#define HID_OPTIONS "[any, nop, sdl, winkey, xinput]"
#elif XE_PLATFORM_ANDROID
#define APU_OPTIONS "[any, nop]"
#define GPU_OPTIONS "[any, vulkan, null]"
#define HID_OPTIONS "[any, android, nop]"
#elif XE_PLATFORM_LINUX
#define APU_OPTIONS "[any, alsa, nop, sdl]"
#define GPU_OPTIONS "[any, vulkan, null]"
#define HID_OPTIONS "[any, nop, sdl]"
#else
#define APU_OPTIONS "[any, nop, sdl]"
#define GPU_OPTIONS "[any, vulkan, null]"
#define HID_OPTIONS "[any, nop, sdl]"
#endif"""

OLD_HID_FACTORY = """    Factory<hid::InputDriver, ui::Window*, size_t> factory;
#if XE_PLATFORM_WIN32
    factory.Add("xinput", xe::hid::xinput::Create);
#endif  // XE_PLATFORM_WIN32
#if !XE_PLATFORM_ANDROID
    factory.Add("sdl", xe::hid::sdl::Create);
#endif  // !XE_PLATFORM_ANDROID"""
NEW_HID_FACTORY = """    Factory<hid::InputDriver, ui::Window*, size_t> factory;
#if XE_PLATFORM_WIN32
    factory.Add("xinput", xe::hid::xinput::Create);
#endif  // XE_PLATFORM_WIN32
#if XE_PLATFORM_ANDROID
    factory.Add("android", [](ui::Window* window, size_t window_z_order)
                    -> std::unique_ptr<hid::InputDriver> {
      return std::make_unique<xe::hid::AndroidInputDriver>(window, window_z_order);
    });
#endif  // XE_PLATFORM_ANDROID
#if !XE_PLATFORM_ANDROID
    factory.Add("sdl", xe::hid::sdl::Create);
#endif  // !XE_PLATFORM_ANDROID"""

EMULATOR_SOURCE = XENIA / "src" / "xenia" / "emulator.cc"

OLD_A64_INCLUDE = """#if XE_ARCH_AMD64
#include "xenia/cpu/backend/x64/x64_backend.h"
#endif  // XE_ARCH"""
NEW_A64_INCLUDE = """#if XE_ARCH_AMD64
#include "xenia/cpu/backend/x64/x64_backend.h"
#elif XE_ARCH_ARM64
#include "xenia/cpu/backend/a64/a64_backend.h"
#endif  // XE_ARCH"""

OLD_A64_FACTORY = """#if XE_ARCH_AMD64
  if (cvars::cpu == "x64") {
    backend.reset(new xe::cpu::backend::x64::X64Backend());
  }
#endif  // XE_ARCH
  if (cvars::cpu == "any") {
    if (!backend) {
#if XE_ARCH_AMD64
      backend.reset(new xe::cpu::backend::x64::X64Backend());
#endif  // XE_ARCH
    }
  }"""
NEW_A64_FACTORY = """#if XE_ARCH_AMD64
  if (cvars::cpu == "x64") {
    backend.reset(new xe::cpu::backend::x64::X64Backend());
  }
#elif XE_ARCH_ARM64
  if (cvars::cpu == "a64") {
    backend.reset(new xe::cpu::backend::a64::A64Backend());
  }
#endif  // XE_ARCH
  if (cvars::cpu == "any") {
    if (!backend) {
#if XE_ARCH_AMD64
      backend.reset(new xe::cpu::backend::x64::X64Backend());
#elif XE_ARCH_ARM64
      backend.reset(new xe::cpu::backend::a64::A64Backend());
#endif  // XE_ARCH
    }
  }"""

A64_CPU_SOURCES = """if(XE_ARCH_ARM64_VAL)
  file(GLOB XE_CPU_A64_SRCS "${XE_SRC}/xenia/cpu/backend/a64/*.cc")
  list(FILTER XE_CPU_A64_SRCS EXCLUDE REGEX "_win\\.cc$|test")
  list(APPEND XE_CPU_SRCS ${XE_CPU_A64_SRCS})
endif()
"""


def fail(message: str) -> None:
    print(f"Android compatibility patch: ERROR: {message}", file=sys.stderr)
    raise SystemExit(1)


def main() -> None:
    if not CMAKE.is_file() or not (XENIA / "src").is_dir():
        fail("Xeo/Xenia sources are missing. Run runtime/xeo/setup.sh first.")
    if not APP_MAIN.is_file():
        fail(f"Xeo Android app entry point is missing: {APP_MAIN}")
    if not EMULATOR_SOURCE.is_file():
        fail(f"Xeo emulator implementation is missing: {EMULATOR_SOURCE}")
    if not PATCH_SOURCE.is_file():
        fail(f"Owned patch source is missing: {PATCH_SOURCE}")

    source = PATCH_SOURCE.read_text(encoding="utf-8")
    if TARGET_SOURCE.exists():
        current = TARGET_SOURCE.read_text(encoding="utf-8")
        if current != source:
            fail(f"Refusing to overwrite different upstream file: {TARGET_SOURCE}")
    else:
        TARGET_SOURCE.write_text(source, encoding="utf-8")

    # The pinned Xenia source has no legacy pthread_self uintptr_t cast in mutex.cc.
    # Treat this as a no-op rather than rejecting a clean upstream revision.
    print("Android compatibility patch: pthread_t adaptation not needed for pinned Xenia revision.")

    cmake_text = CMAKE.read_text(encoding="utf-8")
    changed = False

    if NEW_PATCHER_BLOCK not in cmake_text:
        if cmake_text.count(OLD_PATCHER_BLOCK) != 1:
            fail("Expected optional Xenia patcher source block not found exactly once.")
        cmake_text = cmake_text.replace(OLD_PATCHER_BLOCK, NEW_PATCHER_BLOCK, 1)
        changed = True
    if NEW_APP_BLOCK not in cmake_text:
        if cmake_text.count(OLD_APP_BLOCK) != 1:
            fail("Expected Xenia app source block not found exactly once.")
        cmake_text = cmake_text.replace(OLD_APP_BLOCK, NEW_APP_BLOCK, 1)
        changed = True
    if A64_CPU_SOURCES.strip() not in cmake_text:
        marker = "list(REMOVE_DUPLICATES XE_CPU_SRCS)"
        if cmake_text.count(marker) != 1:
            fail("Expected CPU source-list marker not found exactly once.")
        cmake_text = cmake_text.replace(marker, A64_CPU_SOURCES + marker, 1)
        changed = True
    if NEW_FILTER not in cmake_text:
        if cmake_text.count(OLD_FILTER) != 1:
            fail("Expected source-filter anchor not found exactly once; upstream CMake changed.")
        cmake_text = cmake_text.replace(OLD_FILTER, NEW_FILTER, 1)
        changed = True

    if "console_window_android.cc" not in cmake_text:
        if cmake_text.count(PLATFORM_ANCHOR) != 1:
            fail("Expected Android platform-source anchor not found exactly once.")
        cmake_text = cmake_text.replace(
            PLATFORM_ANCHOR, PLATFORM_ANCHOR + PLATFORM_LINE, 1
        )
        changed = True

    if "console_window_posix" not in cmake_text or "console_window_android.cc" not in cmake_text:
        fail("Post-patch CMake validation failed.")

    if changed:
        temp = CMAKE.with_suffix(".cmake.tmp")
        temp.write_text(cmake_text, encoding="utf-8")
        temp.replace(CMAKE)

    app_text = APP_MAIN.read_text(encoding="utf-8")
    app_changed = False
    for old_block, new_block, label in (
        (OLD_HID_INCLUDE, NEW_HID_INCLUDE, "Android HID include"),
        (OLD_HID_OPTIONS, NEW_HID_OPTIONS, "Android HID options"),
        (OLD_HID_FACTORY, NEW_HID_FACTORY, "Android HID driver registration"),
    ):
        if new_block not in app_text:
            if app_text.count(old_block) != 1:
                fail(f"Expected {label} patch anchor not found exactly once.")
            app_text = app_text.replace(old_block, new_block, 1)
            app_changed = True

    if app_changed:
        app_temp = APP_MAIN.with_suffix(".cc.tmp")
        app_temp.write_text(app_text, encoding="utf-8")
        app_temp.replace(APP_MAIN)

    if "AndroidInputDriver" not in app_text or 'factory.Add("android"' not in app_text:
        fail("Android gamepad input driver was not registered in the emulator HID factory.")

    emulator_text = EMULATOR_SOURCE.read_text(encoding="utf-8")
    emulator_changed = False
    if NEW_A64_INCLUDE not in emulator_text:
        if emulator_text.count(OLD_A64_INCLUDE) != 1:
            fail("Expected emulator CPU-backend include block not found exactly once.")
        emulator_text = emulator_text.replace(OLD_A64_INCLUDE, NEW_A64_INCLUDE, 1)
        emulator_changed = True
    if NEW_A64_FACTORY not in emulator_text:
        if emulator_text.count(OLD_A64_FACTORY) != 1:
            fail("Expected emulator CPU-backend factory block not found exactly once.")
        emulator_text = emulator_text.replace(OLD_A64_FACTORY, NEW_A64_FACTORY, 1)
        emulator_changed = True
    if emulator_changed:
        emulator_temp = EMULATOR_SOURCE.with_suffix(".cc.tmp")
        emulator_temp.write_text(emulator_text, encoding="utf-8")
        emulator_temp.replace(EMULATOR_SOURCE)

    if "A64Backend" not in emulator_text or "xenia/cpu/backend/a64/a64_backend.h" not in emulator_text:
        fail("ARM64 PPC JIT backend is not wired into Emulator::Setup.")

    print("Android compatibility patch: PASS (Android console, HID and ARM64 PPC JIT wired; optional app files guarded).")


if __name__ == "__main__":
    main()
