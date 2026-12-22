#!/usr/bin/env python3
"""Verify that every Vulkan SPIR-V header included by Xenia was generated."""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "runtime" / "xeo" / "xenia-upstream" / "src"
INCLUDE = re.compile(
    r'#include\\s+"xenia/(gpu|ui)/shaders/bytecode/vulkan_spirv/([^"]+\\.h)"'
)


def main() -> int:
    missing = []
    checked = 0
    for area in ("gpu", "ui"):
        source_root = SRC / "xenia" / area
        if not source_root.is_dir():
            print(f"Missing Xenia source directory: {source_root}", file=sys.stderr)
            return 1
        for source in source_root.rglob("*"):
            if not source.is_file() or source.suffix not in (".cc", ".h", ".hpp"):
                continue
            try:
                contents = source.read_text(encoding="utf-8", errors="ignore")
            except OSError as error:
                print(f"Cannot read {source}: {error}", file=sys.stderr)
                return 1
            for match in INCLUDE.finditer(contents):
                checked += 1
                target_area, filename = match.groups()
                generated = SRC / "xenia" / target_area / "shaders" / "bytecode" / "vulkan_spirv" / filename
                if not generated.is_file() or generated.stat().st_size == 0:
                    missing.append(generated.relative_to(SRC).as_posix())
    if checked == 0:
        print("No Vulkan shader header includes were discovered; refusing an empty verification.", file=sys.stderr)
        return 1
    if missing:
        print("Missing generated Vulkan shader headers:", file=sys.stderr)
        for item in sorted(set(missing)):
            print(f"  {item}", file=sys.stderr)
        return 1
    print(f"Verified {checked} Vulkan SPIR-V header references.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
