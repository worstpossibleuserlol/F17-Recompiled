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
MUTEX_SOURCE = BASE / "mutex.cc"

OLD_FILTER = 'list(FILTER XE_BASE_SRCS EXCLUDE REGEX "test|_demo|debugging_mac|console_app_main")'
NEW_FILTER = 'list(FILTER XE_BASE_SRCS EXCLUDE REGEX "test|_demo|debugging_mac|console_app_main|console_window_posix")'
PLATFORM_ANCHOR = "set(XE_BASE_PLATFORM_SRCS\n"
PLATFORM_LINE = "  " + "$" + "{XE_SRC}/xenia/base/console_window_android.cc\n"
MUTEX_BAD = "return static_cast<uint64_t>(reinterpret_cast<uintptr_t>(pthread_self()));"
MUTEX_GOOD = "return static_cast<uint64_t>(pthread_self());"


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

    if not MUTEX_SOURCE.is_file():
        fail(f"Expected Xenia mutex source is missing: {MUTEX_SOURCE}")
    mutex_text = MUTEX_SOURCE.read_text(encoding="utf-8")
    if MUTEX_GOOD not in mutex_text:
        if mutex_text.count(MUTEX_BAD) != 1:
            fail("Expected pthread_self cast not found exactly once; upstream mutex source changed.")
        mutex_text = mutex_text.replace(MUTEX_BAD, MUTEX_GOOD, 1)
        temporary_mutex = MUTEX_SOURCE.with_suffix(".cc.tmp")
        temporary_mutex.write_text(mutex_text, encoding="utf-8")
        temporary_mutex.replace(MUTEX_SOURCE)

    cmake_text = CMAKE.read_text(encoding="utf-8")
    changed = False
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
