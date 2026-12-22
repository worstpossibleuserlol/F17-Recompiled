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


def fail(message: str) -> None:
    print(f"Android compatibility patch: ERROR: {message}", file=sys.stderr)
    raise SystemExit(1)


def main() -> None:
    if not CMAKE.is_file() or not (XENIA / "src").is_dir():
        fail("Xeo/Xenia sources are missing. Run runtime/xeo/setup.sh first.")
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

    print("Android compatibility patch: PASS (POSIX desktop console excluded; Android no-op factory included).")


if __name__ == "__main__":
    main()
